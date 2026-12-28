package com.bugscope.agent;

import java.util.List;

/** Test modunun sonucu. Raporu ve Jenkins'teki rengi bu belirler. */
public record TestReport(Outcome outcome, String warning, List<Gap> gaps,
                         List<ScenarioResult> results, List<String> rejected) {

    public enum Outcome {
        /** Yesil: deploy'a gecilir. */
        GECTI,
        /** Sari: bozuk kural yok ama yapay zeka calisamadi ya da bir senaryo sonuc vermedi. Deploy'a gecilir. */
        UYARI,
        /** Kirmizi: pipeline durur. */
        KALDI
    }
}
