package com.bugscope.agent;

import java.util.List;

/** Bir senaryonun son durumu: ilk deneme, gerekiyorsa yorum ve ikinci deneme. */
public record ScenarioResult(Scenario scenario, RunResult first, Evaluation evaluation,
                             Scenario retried, RunResult second, Verdict verdict) {

    public enum Verdict {
        PASSED("Geçti"),
        PASSED_ON_RETRY("İkinci denemede geçti"),
        RULE_BROKEN("Kaldı: kural bozuk"),
        INCONCLUSIVE("Sonuç alınamadı");

        private final String label;

        Verdict(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    static ScenarioResult passedAtFirst(Scenario scenario, RunResult first) {
        return new ScenarioResult(scenario, first, null, null, null, Verdict.PASSED);
    }

    static ScenarioResult afterRetry(Scenario scenario, RunResult first, Evaluation evaluation,
                                     Scenario retried, RunResult second) {
        Verdict verdict = switch (second.status()) {
            case PASSED -> Verdict.PASSED_ON_RETRY;
            case CHECK_FAILED -> Verdict.RULE_BROKEN;
            case STEP_ERROR -> Verdict.INCONCLUSIVE;
        };
        return new ScenarioResult(scenario, first, evaluation, retried, second, verdict);
    }

    /** Sonucu belirleyen deneme. */
    RunResult last() {
        return second == null ? first : second;
    }

    /** Son denemede calisan adimlar (yapay zeka duzelttiyse yeni hali). */
    List<Step> lastSteps() {
        return retried == null ? scenario.steps() : retried.steps();
    }
}
