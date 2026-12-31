package com.bugscope.agent;

import com.bugscope.agent.ScenarioResult.Verdict;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** Sonuclari okunur bir HTML raporuna cevirir. Jenkins build sayfasindan acilir. */
class ReportWriter {

    private static final Map<String, String> LABELS = Map.of(
            "CRITICAL", "Kritik", "HIGH", "Yüksek", "MEDIUM", "Orta", "LOW", "Düşük",
            "YUKSEK", "Yüksek", "ORTA", "Orta", "DUSUK", "Düşük");
    private static final Map<String, String> SUSPECTS = Map.of(
            "UYGULAMA", "Uygulama kodu", "TEST", "Testin kendisi", "ORTAM", "Ortam (tarayıcı, port, ağ)");

    private static final List<String> PRIORITY_ORDER = List.of("YUKSEK", "ORTA", "DUSUK");
    /** Bundan uzun basliklar acilista daha kucuk yazilir. */
    private static final int LONG_TITLE = 55;

    private static final String DEPLOY_NEXT = "Deploy aşamasına geçilir";
    private static final String TEST_REPORT = "ai-rapor.html";

    private final Path dir;

    ReportWriter(Path dir) {
        this.dir = dir;
    }

    /** Onceki calismanin raporlarini siler, stil dosyasini kopyalar. */
    void prepare() throws IOException {
        Files.createDirectories(dir);
        try (Stream<Path> old = Files.list(dir)) {
            for (Path file : old.toList()) {
                Files.delete(file);
            }
        }
        // Jenkins guvenlik nedeniyle sayfa icindeki stilleri engeller; ayri dosyadaki stil calisir
        try (var css = ReportWriter.class.getResourceAsStream("/rapor.css")) {
            Files.write(dir.resolve("rapor.css"), css.readAllBytes());
        }
    }

    void writeTestReport(TestReport report, RunSummary summary, Commentator.Comment comment) {
        List<ScenarioResult> results = report.allResults();
        List<Gap> gaps = report.gaps().stream()
                .sorted(Comparator.comparingInt(g -> PRIORITY_ORDER.indexOf(g.priority()))).toList();
        for (int i = 0; i < results.size(); i++) {
            byte[] png = results.get(i).last().screenshot();
            if (png.length > 0) {
                write(imageName(i), png);
            }
        }
        StringBuilder html = new StringBuilder();
        String commentHtml = SummarySections.comment(comment);
        appendOpening(html, report, commentHtml);
        html.append("<main>\n");
        if (report.outcome() == TestReport.Outcome.KALDI) {
            html.append(commentHtml); // acilista bozuk kural anlatiliyor, yorum altina gelir
        }
        SummarySections.appendStages(html, report, summary);
        html.append("<div id=\"testler\">\n");
        int aiCount = report.results().size();
        if (aiCount > 0) {
            boolean allFromGaps = report.results().stream().allMatch(r -> gapNumber(gaps, r) > 0);
            appendTests(html, (allFromGaps ? "Eksiklerden denenen " + aiCount + " test: " : "Yapay zekânın denediği " + aiCount + " test: ")
                    + countText(report.results()), "", results, 0, aiCount, gaps);
        }
        if (!report.backup().isEmpty()) {
            appendTests(html, "Hazır testler: " + countText(report.backup()),
                    "Bunlar projede hazır duran testler. Yapay zekâ yazmadı"
                            + (gaps.isEmpty() ? "." : ", aşağıdaki listeye göre de seçilmedi."),
                    results, aiCount, results.size(), gaps);
        }
        html.append("</div>\n");
        appendGaps(html, gaps, results);
        SummarySections.appendCoverage(html, summary.coverage());
        if (!report.rejected().isEmpty()) {
            html.append("<h2>Kullanılmayan senaryolar</h2>\n<p class=\"soluk\">Yapay zekâ bunları hatalı yazdığı için çalıştırılmadı.</p>\n<ul class=\"liste\">");
            report.rejected().forEach(r -> html.append("<li>").append(esc(r)).append("</li>"));
            html.append("</ul>\n");
        }
        html.append("</main>\n");
        writePage(TEST_REPORT, "AI Agent test raporu", html);
        write("sonuc.txt", report.outcome().name()); // Jenkinsfile bunu okuyup rengi belirler
    }

    /** Bir grup testin kucuk resimleri ve (gizli) adimlari: results listesinin from..to arasi. */
    private static void appendTests(StringBuilder html, String title, String note, List<ScenarioResult> results,
                                    int from, int to, List<Gap> gaps) {
        html.append("<h2>").append(title).append("</h2>\n");
        if (!note.isEmpty()) {
            html.append("<p class=\"soluk aciklama\">").append(note).append("</p>\n");
        }
        html.append("<ul class=\"sira\">\n");
        for (int i = from; i < to; i++) {
            appendTile(html, i, results.get(i), gapNumber(gaps, results.get(i)));
        }
        html.append("</ul>\n");
        for (int i = from; i < to; i++) {
            appendDetail(html, i, results.get(i));
        }
    }

    /** Senaryonun denedigi eksigin listedeki sirasi (1, 2, ...); listede yoksa 0. */
    private static int gapNumber(List<Gap> gaps, ScenarioResult result) {
        for (int i = 0; i < gaps.size(); i++) {
            if (gaps.get(i).rule().equals(result.scenario().rule())) {
                return i + 1;
            }
        }
        return 0;
    }

    /** Deploy bittikten sonra hazir rapordaki deploy bilgisini gunceller; baska hicbir yere dokunmaz. */
    void writeDeployResult(boolean success) throws IOException {
        Path file = dir.resolve(TEST_REPORT);
        String html = Files.readString(file, StandardCharsets.UTF_8);
        write(TEST_REPORT, html
                .replace(SummarySections.DEPLOY_WAITING, success ? SummarySections.DEPLOY_DONE : SummarySections.DEPLOY_FAILED)
                .replace("</b>" + DEPLOY_NEXT + "</p>", "</b>" + (success ? "Deploy tamamlandı" : "Deploy başarısız oldu") + "</p>"));
    }

    /** Sayfanin buyuk acilisi: kalan test varsa o, yoksa genel sonuc. */
    private static void appendOpening(StringBuilder html, TestReport report, String commentHtml) {
        List<ScenarioResult> results = report.allResults();
        int shown = 0;
        if (report.outcome() == TestReport.Outcome.KALDI) {
            shown = firstWith(results, Verdict.RULE_BROKEN);
            if (shown < 0) {
                shown = firstWith(results, Verdict.INCONCLUSIVE);
            }
        }
        boolean hasImage = shown >= 0 && shown < results.size() && results.get(shown).last().screenshot().length > 0;
        String image = hasImage ? imageName(shown) : "";
        switch (report.outcome()) {
            case GECTI -> appendHero(html, "gecti", "Geçti", DEPLOY_NEXT, "Bozuk kural bulunmadı",
                    "", image, commentHtml);
            case UYARI -> appendHero(html, "uyari", "Uyarı", DEPLOY_NEXT,
                    report.backup().isEmpty() ? "Bazı testler sonuç vermedi"
                            : report.gaps().isEmpty() ? "Yapay zekâ çalışamadı" : "Yapay zekânın testleri çalışmadı",
                    report.warning(), image, commentHtml);
            case KALDI -> {
                if (shown < 0) {
                    appendHero(html, "kaldi", "Kaldı", "Deploy yapılmadı", "Çalışan senaryo yok", report.warning(), "", "");
                    return;
                }
                ScenarioResult r = results.get(shown);
                String text = r.evaluation() == null ? r.last().message() : r.evaluation().explanation();
                String facts = "<p class=\"bilgi\"><span>" + r.last().failedStep() + ". adımda kaldı</span><span>Kural "
                        + esc(r.scenario().rule()) + "</span>"
                        + (r.evaluation() == null || r.verdict() != Verdict.RULE_BROKEN ? ""
                        : "<span>Önem önerisi: " + label(r.evaluation().severity()) + "</span>") + "</p>\n"
                        + "<p class=\"dugmeler\"><a href=\"#test-" + (shown + 1) + "\">Adımları göster</a>"
                        + (hasImage ? "<a href=\"" + image + "\">Kaldığı andaki sayfa</a>" : "") + "</p>\n";
                appendHero(html, "kaldi", tileLabel(r.verdict()), "Deploy yapılmadı", r.scenario().title(), text, image, facts);
                if (!report.warning().isEmpty()) {
                    html.append("<p class=\"not\">").append(esc(report.warning())).append("</p>\n");
                }
            }
        }
    }

    private static int firstWith(List<ScenarioResult> results, Verdict verdict) {
        for (int i = 0; i < results.size(); i++) {
            if (results.get(i).verdict() == verdict) {
                return i;
            }
        }
        return -1;
    }

    /** @param extraHtml hazir HTML; diger metinler burada kacislanir */
    private static void appendHero(StringBuilder html, String css, String tag, String deploy, String title,
                                   String text, String image, String extraHtml) {
        html.append("<div class=\"acilis ").append(css).append(image.isEmpty() ? " resimsiz" : "").append("\">\n");
        if (!image.isEmpty()) {
            html.append("<img src=\"").append(image).append("\" alt=\"\">\n");
        }
        html.append("<div class=\"metin\">\n<p class=\"durum\"><b>").append(tag).append("</b>").append(deploy)
                .append("</p>\n<h1").append(title.length() > LONG_TITLE ? " class=\"uzun\"" : "").append(">")
                .append(esc(title)).append("</h1>\n").append(text.isEmpty() ? "" : "<p class=\"ozet\">" + esc(text) + "</p>\n")
                .append(extraHtml).append("</div>\n</div>\n");
    }

    /** Ornek: "2 geçti, 1 kaldı" */
    private static String countText(List<ScenarioResult> results) {
        long broken = results.stream().filter(r -> r.verdict() == Verdict.RULE_BROKEN).count();
        long unclear = results.stream().filter(r -> r.verdict() == Verdict.INCONCLUSIVE).count();
        return (results.size() - broken - unclear) + " geçti"
                + (broken > 0 ? ", " + broken + " kaldı" : "")
                + (unclear > 0 ? ", " + unclear + " sonuç vermedi" : "");
    }

    /** Testin kucuk resmi. Alttaki cizgi tamamlanan adimlari gosterir; tiklaninca adimlar acilir. */
    private static void appendTile(StringBuilder html, int index, ScenarioResult r, int gapNumber) {
        int total = r.lastSteps().size();
        int done = r.last().isPassed() ? total : r.last().failedStep() - 1;
        String note = switch (r.verdict()) {
            case PASSED -> "İlk denemede tamamlandı.";
            case PASSED_ON_RETRY -> "İkinci denemede tamamlandı.";
            case RULE_BROKEN -> "Tekrar denendi, yine kaldı.";
            case INCONCLUSIVE -> "Senaryo kuralı deneyemedi, kural hakkında karar verilmedi.";
        };
        html.append("<li class=\"").append(tileCss(r.verdict())).append("\"><a href=\"#test-").append(index + 1).append("\">");
        if (r.last().screenshot().length > 0) {
            html.append("<img src=\"").append(imageName(index)).append("\" alt=\"\">");
        }
        html.append("<h3>").append(esc(r.scenario().title())).append("</h3><progress max=\"").append(total)
                .append("\" value=\"").append(done).append("\"></progress></a>\n<p><b>").append(tileLabel(r.verdict()))
                .append("</b> ").append(done).append(" / ").append(total).append(" adım</p>\n<p class=\"soluk\">")
                .append(gapNumber > 0 ? "Listedeki " + gapNumber + ". eksik. " : "")
                .append(note).append("</p></li>\n");
    }

    private static String tileCss(Verdict verdict) {
        return switch (verdict) {
            case PASSED, PASSED_ON_RETRY -> "gecti";
            case RULE_BROKEN -> "kaldi";
            case INCONCLUSIVE -> "uyari";
        };
    }

    private static String tileLabel(Verdict verdict) {
        return switch (verdict) {
            case PASSED, PASSED_ON_RETRY -> "Geçti";
            case RULE_BROKEN -> "Kaldı";
            case INCONCLUSIVE -> "Sonuç yok";
        };
    }

    /** Adimlar. Sayfada gizlidir, kucuk resme veya "Adımları göster"e tiklaninca acilir (rapor.css, :target). */
    private static void appendDetail(StringBuilder html, int index, ScenarioResult r) {
        Scenario s = r.scenario();
        html.append("<section class=\"ayrinti\" id=\"test-").append(index + 1).append("\">\n<a class=\"kapat\" href=\"#testler\">Kapat</a>\n<h3>")
                .append(esc(s.title())).append("</h3>\n<p class=\"soluk\">Kural ").append(esc(s.rule())).append(". ")
                .append(esc(s.reason())).append("</p>\n");
        if (r.evaluation() != null) {
            html.append("<p><b>Yapay zekânın yorumu:</b> ").append(esc(r.evaluation().explanation())).append("</p>\n");
        }
        html.append("<div class=\"denemeler\">\n");
        if (r.second() == null) {
            appendSteps(html, "Adımlar", s.steps(), r.first());
        } else {
            appendSteps(html, "İlk deneme", s.steps(), r.first());
            appendSteps(html, r.evaluation() != null && !r.evaluation().fixedSteps().isEmpty()
                    ? "Son deneme (adımları yapay zekâ düzeltti)" : "Son deneme", r.lastSteps(), r.second());
        }
        html.append("</div>\n");
        if (!r.last().isPassed() && !r.last().pageState().isEmpty()) {
            html.append("<details><summary>Kaldığı andaki sayfanın yazıları</summary><pre>").append(esc(r.last().pageState()))
                    .append("</pre></details>\n");
        }
        html.append("</section>\n");
    }

    private static void appendSteps(StringBuilder html, String title, List<Step> steps, RunResult result) {
        html.append("<div><h4>").append(title).append("</h4>\n<ol>");
        for (int i = 1; i <= steps.size(); i++) {
            boolean done = result.isPassed() || i < result.failedStep();
            boolean failed = !done && i == result.failedStep();
            html.append("<li class=\"").append(done ? "tamam" : failed ? "kalan" : "bos").append("\">")
                    .append(esc(steps.get(i - 1).describe())).append(failed ? " <b>Burada kaldı</b>" : "").append("</li>");
        }
        html.append("</ol>\n");
        if (!result.isPassed()) {
            html.append("<p class=\"soluk\">").append(esc(result.message())).append("</p>\n");
        }
        html.append("</div>\n");
    }

    private static void appendGaps(StringBuilder html, List<Gap> gaps, List<ScenarioResult> results) {
        if (gaps.isEmpty()) {
            return;
        }
        html.append("<h2>Eksik testler, öncelik sırasıyla</h2>\n<p class=\"soluk aciklama\">")
                .append("Yapay zekâya göre projede bu kuralların testi yok ya da yetersiz. ")
                .append(results.stream().noneMatch(r -> gapNumber(gaps, r) > 0) ? "Bu çalışmada hiçbiri denenmedi."
                        : "“Denendi, geçti” yazanlarda uygulama doğru çalıştı; projeye kalıcı test eklemek yine iyi olur.")
                .append("</p>\n<ol class=\"eksikler\">\n");
        for (int i = 0; i < gaps.size(); i++) {
            Gap gap = gaps.get(i);
            int number = i + 1;
            String mark = results.stream().filter(r -> gapNumber(gaps, r) == number).findFirst()
                    .map(r -> "<em class=\"" + tileCss(r.verdict()) + "\">Denendi, " + switch (r.verdict()) {
                        case PASSED, PASSED_ON_RETRY -> "geçti";
                        case RULE_BROKEN -> "kaldı";
                        case INCONCLUSIVE -> "sonuç vermedi";
                    } + "</em>").orElse("<em>Denenmedi</em>");
            html.append("<li><i>").append(i + 1).append("</i><div><b>").append(esc(gap.description())).append("</b><span class=\"soluk\">Kural ")
                    .append(esc(gap.rule())).append(", öncelik: ").append(label(gap.priority())).append("</span>").append(mark).append("</div></li>\n");
        }
        html.append("</ol>\n");
    }

    void writeFailureReport(List<FailedTest> failures, Map<Integer, FailureAnalysis> analyses, String warning) {
        StringBuilder html = new StringBuilder();
        if (failures.isEmpty()) {
            appendHero(html, "kaldi", "Kaldı", "Deploy yapılmadı", "Başarısız test bulunamadı",
                    "Derleme hatası olabilir. Jenkins'te Console Output sayfasına bak.", "", "");
        } else {
            appendHero(html, "kaldi", "Kaldı", "Deploy yapılmadı", failures.size() + " test başarısız",
                    "Pipeline bu aşamada durdu.", "", "");
        }
        if (!warning.isEmpty()) {
            html.append("<p class=\"not\">").append(esc(warning)).append("</p>\n");
        }
        html.append("<main>\n");
        for (int i = 0; i < failures.size(); i++) {
            FailedTest f = failures.get(i);
            int dot = f.name().indexOf('.');
            html.append("<section class=\"hata\">\n<h2>").append(esc(f.name().substring(dot + 1)))
                    .append("</h2>\n<p class=\"soluk\">").append(esc(f.name().substring(0, Math.max(dot, 0))))
                    .append("</p>\n<dl>\n");
            appendRow(html, "Hata mesajı", f.message().isEmpty() ? "Test bir hata mesajı bırakmadı." : f.message());
            FailureAnalysis a = analyses.get(i + 1);
            if (a != null) {
                appendRow(html, "Yapay zekânın yorumu", a.probableCause());
                appendRow(html, "Nereye bakmalı", a.whereToLook());
                appendRow(html, "Sorun nerede olabilir", SUSPECTS.getOrDefault(a.suspect(), "Belirsiz"));
                appendRow(html, "Önem önerisi", LABELS.getOrDefault(a.severity(), a.severity()));
            }
            html.append("</dl>\n<details><summary>Hata izini göster</summary><pre>").append(esc(f.stackTrace()))
                    .append("</pre></details>\n</section>\n");
        }
        html.append("</main>\n");
        writePage("hata-analizi.html", "AI Agent hata analizi", html);
    }

    private static void appendRow(StringBuilder html, String name, String value) {
        html.append("<div><dt>").append(name).append("</dt><dd>").append(esc(value)).append("</dd></div>\n");
    }

    /** Agent hic calisamadiysa (ornegin anahtar yanlis) nedenini yazar. */
    void writeProblem(String message) {
        StringBuilder html = new StringBuilder();
        appendHero(html, "kaldi", "Kaldı", "Deploy yapılmadı", "Agent çalışamadı", message, "", "");
        writePage(TEST_REPORT, "AI Agent test raporu", html);
        write("sonuc.txt", TestReport.Outcome.KALDI.name());
    }

    private static String label(String value) {
        return esc(LABELS.getOrDefault(value, value));
    }

    private static String imageName(int index) {
        return "test-" + (index + 1) + ".png";
    }

    private void writePage(String fileName, String title, StringBuilder content) {
        String date = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"));
        write(fileName, """
                <!DOCTYPE html>
                <html lang="tr">
                <head><meta charset="UTF-8"><meta name="viewport" content="width=device-width, initial-scale=1">
                <title>%1$s | BugScope</title><link rel="stylesheet" href="rapor.css"></head>
                <body>
                <header><b>BugScope</b><span>%1$s</span><time>%2$s</time></header>
                %3$s<footer>Yapay zekânın yorumları kesin değildir, bir insan kontrol etmelidir.</footer>
                </body>
                </html>
                """.formatted(title, date, content));
    }

    private void write(String fileName, String text) {
        write(fileName, text.getBytes(StandardCharsets.UTF_8));
    }

    private void write(String fileName, byte[] content) {
        try {
            Files.write(dir.resolve(fileName), content);
        } catch (IOException e) {
            throw new UncheckedIOException("Rapor yazılamadı: " + fileName, e);
        }
    }

    static String esc(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
