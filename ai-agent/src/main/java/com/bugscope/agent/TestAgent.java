package com.bugscope.agent;

import com.bugscope.agent.ScenarioResult.Verdict;
import com.bugscope.agent.TestReport.Outcome;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * Agent'in karar dongusu: planla -> calistir -> degerlendir -> gerekirse duzelt ve tekrar dene -> karar ver.
 */
class TestAgent {

    /** Yapay zekaya sorulan iki soru. Unit testlerde sahtesi kullanilir. */
    interface Brain {
        Plan plan() throws GeminiUnavailableException;

        Map<Integer, Evaluation> evaluate(Map<Integer, Scenario> failed, Map<Integer, RunResult> results)
                throws GeminiUnavailableException;
    }

    private final Brain brain;
    private final Function<Scenario, RunResult> runner;
    private final List<Scenario> backupScenarios;

    TestAgent(Brain brain, Function<Scenario, RunResult> runner, List<Scenario> backupScenarios) {
        this.brain = brain;
        this.runner = runner;
        this.backupScenarios = backupScenarios;
    }

    TestReport run() {
        Plan plan;
        try {
            Console.print("Yapay zeka eksik testleri ariyor...");
            plan = brain.plan();
        } catch (GeminiUnavailableException e) {
            return runBackup("Yapay zekâya ulaşılamadı: " + e.getMessage(), List.of(), List.of(), List.of());
        }
        List<ScenarioResult> results = runAll(plan.scenarios(), true);

        if (results.stream().anyMatch(r -> r.verdict() == Verdict.RULE_BROKEN)) {
            return new TestReport(Outcome.KALDI, "", plan.gaps(), results, List.of(), plan.rejected());
        }
        if (results.stream().allMatch(r -> r.verdict() == Verdict.INCONCLUSIVE)) {
            // Hic senaryo yok ya da hicbiri sonuc vermedi: asama testsiz gecilmesin
            return runBackup(results.isEmpty() ? "Yapay zekâ çalıştırılabilir bir test yazamadı"
                    : "Yapay zekânın yazdığı testler sonuç vermedi", plan.gaps(), results, plan.rejected());
        }
        if (results.stream().anyMatch(r -> r.verdict() == Verdict.INCONCLUSIVE)) {
            // Denenemeyen kural yesilin icinde kaybolmasin
            return new TestReport(Outcome.UYARI, "Bozuk kural bulunmadı, ama bazı testler sonuç vermedi. O kurallar için karar verilmedi.",
                    plan.gaps(), results, List.of(), plan.rejected());
        }
        return new TestReport(Outcome.GECTI, "", plan.gaps(), results, List.of(), plan.rejected());
    }

    private TestReport runBackup(String reason, List<Gap> gaps, List<ScenarioResult> earlier, List<String> rejected) {
        Console.print(reason + ". Yedek senaryolar calistiriliyor.");
        List<ScenarioResult> backup = runAll(backupScenarios, false);
        boolean allPassed = !backup.isEmpty() && backup.stream()
                .allMatch(r -> r.verdict() == Verdict.PASSED || r.verdict() == Verdict.PASSED_ON_RETRY);
        return new TestReport(allPassed ? Outcome.UYARI : Outcome.KALDI,
                reason + ". Yerine projedeki hazır testler çalıştı"
                + (allPassed ? " ve hepsi geçti." : "."), gaps, earlier, backup, rejected);
    }

    private List<ScenarioResult> runAll(List<Scenario> scenarios, boolean askBrain) {
        Map<Integer, RunResult> firstResults = new TreeMap<>();
        Map<Integer, Scenario> failed = new TreeMap<>();
        for (int i = 0; i < scenarios.size(); i++) {
            RunResult result = runOnce(i + 1, scenarios.get(i));
            firstResults.put(i + 1, result);
            if (!result.isPassed()) {
                failed.put(i + 1, scenarios.get(i));
            }
        }

        Map<Integer, Evaluation> evaluations = Map.of();
        if (askBrain && !failed.isEmpty()) {
            try {
                Console.print("Kalan senaryolar yapay zekaya soruluyor...");
                evaluations = brain.evaluate(failed, firstResults);
            } catch (GeminiUnavailableException e) {
                Console.print("Yorum alinamadi: " + e.getMessage());
            }
        }

        List<ScenarioResult> results = new ArrayList<>();
        for (int i = 0; i < scenarios.size(); i++) {
            Scenario scenario = scenarios.get(i);
            if (firstResults.get(i + 1).isPassed()) {
                results.add(ScenarioResult.passedAtFirst(scenario, firstResults.get(i + 1)));
            } else {
                results.add(retry(i + 1, scenario, firstResults.get(i + 1), evaluations.get(i + 1)));
            }
        }
        return results;
    }

    private ScenarioResult retry(int no, Scenario scenario, RunResult first, Evaluation evaluation) {
        if (evaluation != null && evaluation.scenarioWrong() && evaluation.fixedSteps().isEmpty()) {
            // Senaryo yanlis yazilmis ve duzeltilemedi: ayni yanlisi tekrar deneyip "kural bozuk" deme
            return ScenarioResult.afterRetry(scenario, first, evaluation, scenario, first.asStepError());
        }
        Scenario next = evaluation != null && evaluation.scenarioWrong()
                ? scenario.withSteps(evaluation.fixedSteps()) : scenario;
        RunResult second = runOnce(no, next);
        if (first.status() == RunResult.Status.STEP_ERROR && second.status() == RunResult.Status.CHECK_FAILED) {
            // Kontrol ilk kez simdi kaldi. "Kural bozuk" demek icin iki kez kalmali: bir daha dene.
            second = runOnce(no, next);
        }
        return ScenarioResult.afterRetry(scenario, first, evaluation, next, second);
    }

    private RunResult runOnce(int no, Scenario scenario) {
        RunResult result = runner.apply(scenario);
        Console.print("  Senaryo " + no + " (" + scenario.rule() + "): " + scenario.title() + " -> "
                + (result.isPassed() ? "GECTI" : "KALDI. " + result.message()));
        return result;
    }
}
