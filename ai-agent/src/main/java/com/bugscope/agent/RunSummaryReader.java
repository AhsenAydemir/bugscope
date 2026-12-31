package com.bugscope.agent;

import com.bugscope.agent.RunSummary.Commit;
import com.bugscope.agent.RunSummary.Coverage;
import com.bugscope.agent.RunSummary.PackageCoverage;
import com.bugscope.agent.RunSummary.TestGroup;
import org.w3c.dom.Element;
import org.xml.sax.SAXException;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * Onceki asamalarin biraktigi dosyalardan rapordaki sayilari toplar. Yapay zeka kullanmaz.
 * Bir dosya yoksa o bolum raporda gorunmez; sonuc (yesil, sari, kirmizi) bundan etkilenmez.
 */
class RunSummaryReader {

    /** Bundan kucuk paketlerin yuzdesi yaniltici olur (ornegin sadece main metodu olan ana paket). */
    private static final int MIN_INSTRUCTIONS = 20;

    private final Path projectDir;
    /** Rapor klasoru her calismada silinir; bu dosya onun disinda durur. */
    private final Path previousFile;

    RunSummaryReader(Path projectDir, Path previousFile) {
        this.projectDir = projectDir;
        this.previousFile = previousFile;
    }

    /** Sayilari okur, onceki calismayla karsilastirir ve bir sonraki calisma icin saklar. */
    RunSummary read(TestReport report) {
        List<TestGroup> tests = new ArrayList<>();
        addGroup(tests, "Unit", "surefire-reports", "TEST-.*\\.xml");
        addGroup(tests, "Integration", "failsafe-reports", "TEST-.*IT\\.xml");
        addGroup(tests, "E2E", "failsafe-reports", "TEST-.*E2E\\.xml");
        RunSummary summary = new RunSummary(readCommit(), tests, readCoverage(), "");
        return new RunSummary(summary.commit(), tests, summary.coverage(), compareAndStore(summary, report.gaps().size()));
    }

    private void addGroup(List<TestGroup> groups, String name, String folder, String filePattern) {
        Path dir = projectDir.resolve("target").resolve(folder);
        if (!Files.isDirectory(dir)) {
            return;
        }
        int passed = 0;
        int failed = 0;
        double seconds = 0;
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : files.filter(f -> f.getFileName().toString().matches(filePattern)).toList()) {
                DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
                factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
                Element suite = factory.newDocumentBuilder().parse(file.toFile()).getDocumentElement();
                int bad = (int) (number(suite, "failures") + number(suite, "errors"));
                failed += bad;
                passed += (int) (number(suite, "tests") - number(suite, "skipped")) - bad;
                seconds += number(suite, "time");
            }
        } catch (IOException | ParserConfigurationException | SAXException | NumberFormatException e) {
            Console.print("Uyari: " + name + " test sayisi okunamadi: " + e.getMessage());
            return;
        }
        if (passed + failed > 0) {
            groups.add(new TestGroup(name, passed, failed, seconds));
        }
    }

    private static double number(Element element, String attribute) {
        String value = element.getAttribute(attribute).replace(",", ""); // 1000 saniyeden uzunsa "1,234.5"
        return value.isEmpty() ? 0 : Double.parseDouble(value);
    }

    /** jacoco.csv: her satir bir sinif. Sutunlar: 1 paket, 3-4 komut (kacan, calisan), 5-6 dal (kacan, calisan). */
    private Coverage readCoverage() {
        Path file = projectDir.resolve("target/site/jacoco/jacoco.csv");
        if (!Files.exists(file)) {
            return null;
        }
        Map<String, int[]> packages = new TreeMap<>();
        int[] total = new int[4];
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8).stream().skip(1).toList()) {
                String[] cells = line.split(",");
                int[] sums = packages.computeIfAbsent(cells[1].substring(cells[1].lastIndexOf('.') + 1), k -> new int[4]);
                for (int i = 0; i < 4; i++) {
                    int count = Integer.parseInt(cells[3 + i]);
                    sums[i] += count;
                    total[i] += count;
                }
            }
        } catch (IOException | RuntimeException e) {
            Console.print("Uyari: JaCoCo sonucu okunamadi: " + e.getMessage());
            return null;
        }
        List<PackageCoverage> list = packages.entrySet().stream()
                .filter(e -> e.getValue()[0] + e.getValue()[1] >= MIN_INSTRUCTIONS)
                .map(e -> new PackageCoverage(e.getKey(), percent(e.getValue()[0], e.getValue()[1])))
                .sorted(Comparator.comparingInt(PackageCoverage::percent).reversed()).toList();
        return new Coverage(percent(total[0], total[1]), percent(total[2], total[3]), list);
    }

    private static int percent(int missed, int covered) {
        return missed + covered == 0 ? 100 : 100 * covered / (missed + covered);
    }

    private Commit readCommit() {
        try {
            Process git = new ProcessBuilder("git", "log", "-1", "--format=%h%n%s")
                    .directory(projectDir.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            String output = new String(git.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (git.waitFor(10, TimeUnit.SECONDS) && git.exitValue() == 0) {
                String[] lines = output.strip().split("\\R", 2);
                return new Commit(lines[0], lines.length > 1 ? lines[1] : "");
            }
        } catch (IOException e) {
            Console.print("Uyari: commit bilgisi okunamadi: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return null;
    }

    private String compareAndStore(RunSummary now, int gapCount) {
        List<String> parts = new ArrayList<>();
        Properties old = new Properties();
        if (Files.exists(previousFile)) {
            try (Reader reader = Files.newBufferedReader(previousFile)) {
                old.load(reader);
            } catch (IOException | IllegalArgumentException e) {
                Console.print("Uyari: onceki calisma okunamadi: " + e.getMessage());
            }
        }
        int testCount = now.passedTests() + now.failedTests();
        addDifference(parts, old, "test", testCount, "test sayısı");
        if (now.coverage() != null) {
            addDifference(parts, old, "kapsam", now.coverage().instructions(), "kod kapsamı");
            old.setProperty("kapsam", String.valueOf(now.coverage().instructions()));
        }
        if (gapCount > 0) { // 0: yapay zeka cevap vermedi, eksik yok demek degil
            addDifference(parts, old, "eksik", gapCount, "bulunan eksik sayısı");
            old.setProperty("eksik", String.valueOf(gapCount));
        }
        old.setProperty("test", String.valueOf(testCount));
        try (Writer writer = Files.newBufferedWriter(previousFile)) {
            old.store(writer, null);
        } catch (IOException e) {
            Console.print("Uyari: bu calismanin sayilari saklanamadi: " + e.getMessage());
        }
        return String.join(", ", parts);
    }

    /** Ornek: "test sayısı 3 arttı" veya "kod kapsamı aynı" */
    private static void addDifference(List<String> parts, Properties old, String key, int now, String label) {
        String before = old.getProperty(key, "");
        if (before.matches("\\d{1,9}")) {
            int difference = now - Integer.parseInt(before);
            String unit = key.equals("kapsam") ? " puan" : "";
            parts.add(label + (difference == 0 ? " aynı"
                    : " " + Math.abs(difference) + unit + (difference > 0 ? " arttı" : " azaldı")));
        }
    }
}
