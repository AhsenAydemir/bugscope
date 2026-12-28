package com.bugscope.agent;

import com.bugscope.agent.ScenarioResult.Verdict;
import com.bugscope.agent.Step.Action;
import com.bugscope.agent.TestReport.Outcome;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Agent'in "yesil, sari, kirmizi" kararlari. Tarayici ve Gemini sahtedir. */
class TestAgentTest {

    private static final RunResult PASSED = RunResult.passed();
    private static final RunResult CHECK_FAILED = new RunResult(RunResult.Status.CHECK_FAILED, 2, "olmadi", "");
    private static final RunResult STEP_ERROR = new RunResult(RunResult.Status.STEP_ERROR, 1, "buton yok", "");

    private static final Scenario SCENARIO = scenario("yapay zeka");
    private static final Scenario BACKUP = scenario("yedek");
    private static final List<Step> FIXED = List.of(new Step(Action.GORUNUR, "duzeltilmis", ""));

    private final Deque<RunResult> runResults = new ArrayDeque<>();
    private final List<Scenario> executed = new ArrayList<>();
    private boolean planAvailable = true;
    private boolean evaluationAvailable = true;
    private Evaluation evaluation = new Evaluation(false, "uygulama hatali", "HIGH", List.of());

    private static Scenario scenario(String title) {
        return new Scenario("K1", title, "", List.of(new Step(Action.GORUNUR, "x", "")));
    }

    private TestReport run(RunResult... results) {
        runResults.addAll(List.of(results));
        TestAgent.Brain brain = new TestAgent.Brain() {
            @Override
            public Plan plan() throws GeminiUnavailableException {
                if (!planAvailable) {
                    throw new GeminiUnavailableException("sinir doldu");
                }
                return new Plan(List.of(), List.of(SCENARIO), List.of());
            }

            @Override
            public Map<Integer, Evaluation> evaluate(Map<Integer, Scenario> failed, Map<Integer, RunResult> r)
                    throws GeminiUnavailableException {
                if (!evaluationAvailable) {
                    throw new GeminiUnavailableException("sinir doldu");
                }
                return Map.of(1, evaluation);
            }
        };
        return new TestAgent(brain, s -> {
            executed.add(s);
            return runResults.remove();
        }, List.of(BACKUP)).run();
    }

    @Test
    void senaryoGecerseYesil() {
        assertEquals(Outcome.GECTI, run(PASSED).outcome());
    }

    @Test
    void kuralIkiKezBozulursaKirmizi() {
        TestReport report = run(CHECK_FAILED, CHECK_FAILED);

        assertEquals(Outcome.KALDI, report.outcome());
        assertEquals(Verdict.RULE_BROKEN, report.results().getFirst().verdict());
    }

    @Test
    void yanlisYazilanSenaryoDuzeltilipTekrarDenenir() {
        evaluation = new Evaluation(true, "id yanlis", "LOW", FIXED);

        TestReport report = run(STEP_ERROR, PASSED);

        assertEquals(Outcome.GECTI, report.outcome());
        assertEquals(Verdict.PASSED_ON_RETRY, report.results().getFirst().verdict());
        assertEquals(FIXED, executed.get(1).steps());
    }

    @Test
    void yanlisVeDuzeltilemeyenSenaryoKuraliBozukSaydirmaz() {
        evaluation = new Evaluation(true, "hata kapali degildi", "LOW", List.of());

        TestReport report = run(CHECK_FAILED, PASSED); // PASSED: yerine calisan yedek senaryo

        assertEquals(Verdict.INCONCLUSIVE, report.results().getFirst().verdict());
        assertEquals(Outcome.UYARI, report.outcome());
    }

    @Test
    void kontrolSadeceBirKezKaldiysaBirDahaDenenir() {
        assertEquals(Outcome.GECTI, run(STEP_ERROR, CHECK_FAILED, PASSED).outcome());
    }

    @Test
    void yorumAlinamazsaAyniSenaryoTekrarDenenir() {
        evaluationAvailable = false;

        assertEquals(Outcome.KALDI, run(CHECK_FAILED, CHECK_FAILED).outcome());
        assertEquals(SCENARIO, executed.get(1));
    }

    @Test
    void geminiYoksaYedekSenaryolarCalisirVeSariOlur() {
        planAvailable = false;

        TestReport report = run(PASSED);

        assertEquals(Outcome.UYARI, report.outcome());
        assertEquals(List.of(BACKUP), executed);
    }

    @Test
    void yedekSenaryoKalirsaKirmizi() {
        planAvailable = false;

        assertEquals(Outcome.KALDI, run(STEP_ERROR, STEP_ERROR).outcome());
    }

    @Test
    void hicbirSenaryodanSonucAlinamazsaYedeklerCalisir() {
        assertEquals(Outcome.UYARI, run(STEP_ERROR, STEP_ERROR, PASSED).outcome());
        assertEquals(BACKUP, executed.getLast());
    }

    @Test
    void birSenaryoDenenemezseSari() {
        TestAgent.Brain brain = new TestAgent.Brain() {
            @Override
            public Plan plan() {
                return new Plan(List.of(), List.of(SCENARIO, BACKUP), List.of());
            }

            @Override
            public Map<Integer, Evaluation> evaluate(Map<Integer, Scenario> failed, Map<Integer, RunResult> results) {
                return Map.of();
            }
        };

        TestReport report = new TestAgent(brain, s -> s == SCENARIO ? PASSED : STEP_ERROR, List.of()).run();

        assertEquals(Outcome.UYARI, report.outcome());
    }
}
