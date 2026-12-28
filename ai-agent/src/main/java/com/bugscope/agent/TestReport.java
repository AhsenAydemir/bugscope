package com.bugscope.agent;

import java.util.List;
import java.util.stream.Stream;

/**
 * Test modunun sonucu. Raporu ve Jenkins'teki rengi bu belirler.
 *
 * @param results yapay zekanin yazdigi senaryolarin sonuclari
 * @param backup  yerine calisan hazir (yedek) testlerin sonuclari; gerek olmadiysa bos
 */
public record TestReport(Outcome outcome, String warning, List<Gap> gaps,
                         List<ScenarioResult> results, List<ScenarioResult> backup, List<String> rejected) {

    /** Once yapay zekanin senaryolari, sonra hazir testler. */
    List<ScenarioResult> allResults() {
        return Stream.concat(results.stream(), backup.stream()).toList();
    }

    public enum Outcome {
        /** Yesil: deploy'a gecilir. */
        GECTI,
        /** Sari: bozuk kural yok ama yapay zeka calisamadi ya da bir senaryo sonuc vermedi. Deploy'a gecilir. */
        UYARI,
        /** Kirmizi: pipeline durur. */
        KALDI
    }
}
