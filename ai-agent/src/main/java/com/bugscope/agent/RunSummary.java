package com.bugscope.agent;

import java.util.List;
import java.util.stream.Stream;

/**
 * Bu calismanin sayilari: commit, onceki asamalardaki testler, JaCoCo kapsami ve onceki calismayla fark.
 *
 * @param commit     son commit; okunamadiysa null
 * @param tests      test turu basina sayilar; raporu olmayan tur listede yoktur
 * @param coverage   JaCoCo kapsami; rapor yoksa null
 * @param comparison onceki calismayla fark (cumle); karsilastirilacak calisma yoksa bos
 */
public record RunSummary(Commit commit, List<TestGroup> tests, Coverage coverage, String comparison) {

    public record Commit(String id, String message) {
    }

    /** @param name Unit, Integration veya E2E */
    public record TestGroup(String name, int passed, int failed, double seconds) {
    }

    /** Yuzdeler asagi yuvarlanir; JaCoCo'nun kendi raporu da oyle yapar. */
    public record Coverage(int instructions, int branches, List<PackageCoverage> packages) {
    }

    public record PackageCoverage(String name, int percent) {

        /** Raporda "service" yerine "İş kuralları" yazsin. */
        String label() {
            return switch (name) {
                case "model" -> "Veri modeli";
                case "config" -> "Ayarlar";
                case "security" -> "Güvenlik";
                case "service" -> "İş kuralları";
                case "web" -> "Sayfalar";
                default -> name;
            };
        }
    }

    int passedTests() {
        return tests.stream().mapToInt(TestGroup::passed).sum();
    }

    int failedTests() {
        return tests.stream().mapToInt(TestGroup::failed).sum();
    }

    /** Kapsami en dusuk paket; kapsam olculmediyse bos. */
    Stream<PackageCoverage> weakest() {
        return coverage == null ? Stream.empty()
                : coverage.packages().stream().min((a, b) -> a.percent() - b.percent()).stream();
    }
}
