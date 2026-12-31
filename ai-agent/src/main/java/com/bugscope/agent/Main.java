package com.bugscope.agent;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * AI Agent'in baslangic noktasi. Gorevleri:
 *
 * test   : yeni senaryolar uretir, tarayicida dener, rapor yazar. Kural bozuksa cikis kodu 1 (pipeline durur).
 * analiz : onceki asamalarda kalan testleri aciklar. Build zaten kirmizidir, sonucu degistirmez.
 * deploy-gecti / deploy-kaldi : hazir rapordaki Deploy kutusunu gunceller. Deploy asamasinin sonunda calisir.
 */
public class Main {

    public static void main(String[] args) throws IOException {
        Config config = new Config(Path.of(System.getProperty("agent.klasoru", "ai-agent")));
        ReportWriter report = new ReportWriter(config.reportDir());
        String mode = args.length == 0 ? "test" : args[0];
        switch (mode) {
            case "test" -> {
                report.prepare();
                System.exit(runTests(config, report));
            }
            case "analiz" -> {
                report.prepare();
                analyzeFailures(config, report);
            }
            case "deploy-gecti" -> report.writeDeployResult(true);
            case "deploy-kaldi" -> report.writeDeployResult(false);
            default -> throw new IllegalArgumentException("Bilinmeyen gorev: " + mode + " (test, analiz, deploy-gecti veya deploy-kaldi olmali)");
        }
    }

    private static int runTests(Config config, ReportWriter report) {
        try (AppServer app = new AppServer(config.projectDir(), config.appPort(),
                config.reportDir().resolve("uygulama.log"))) {
            GeminiClient gemini = gemini(config);
            ScenarioPlanner planner = new ScenarioPlanner(gemini, config);
            TestAgent.Brain brain = new TestAgent.Brain() {
                @Override
                public Plan plan() throws GeminiUnavailableException {
                    return planner.plan(explore(app, config));
                }

                @Override
                public Map<Integer, Evaluation> evaluate(Map<Integer, Scenario> failed, Map<Integer, RunResult> results)
                        throws GeminiUnavailableException {
                    return planner.evaluate(failed, results);
                }
            };
            List<Scenario> backup = ScenarioPlanner.readBackupScenarios(config.agentDir().resolve("yedek-senaryolar.json"));
            TestReport result = new TestAgent(brain, new ScenarioRunner(app, config.users(), planner.preconditions())::run, backup).run();
            RunSummary summary = new RunSummaryReader(config.projectDir(),
                    config.agentDir().resolve("target").resolve("onceki-calisma.properties")).read(result);
            report.writeTestReport(result, summary, new Commentator(gemini).comment(result, summary));
            Console.print("AI AGENT SONUCU: " + result.outcome() + ". Rapor: ai-rapor.html");
            return result.outcome() == TestReport.Outcome.KALDI ? 1 : 0;
        } catch (IOException | RuntimeException e) {
            report.writeProblem(String.valueOf(e.getMessage()));
            Console.print("AI AGENT CALISAMADI: " + e.getMessage());
            return 1;
        }
    }

    private static String explore(AppServer app, Config config) {
        try {
            Console.print("Uygulama aciliyor ve sayfalari geziliyor...");
            app.restart();
            return new PageExplorer(app.url(), config.users()).explore();
        } catch (IOException e) {
            throw new IllegalStateException(e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Uygulama açılırken bekleme kesildi", e);
        }
    }

    private static void analyzeFailures(Config config, ReportWriter report) throws IOException {
        List<FailedTest> failures = FailureAnalyzer.readFailures(config.projectDir());
        Map<Integer, FailureAnalysis> analyses = Map.of();
        String warning = "";
        if (!failures.isEmpty()) {
            try {
                analyses = FailureAnalyzer.analyze(gemini(config), failures);
            } catch (GeminiUnavailableException | GeminiConfigException e) {
                warning = "Yapay zekâ açıklaması eklenemedi: " + e.getMessage();
                Console.print(warning);
            }
        }
        report.writeFailureReport(failures, analyses, warning);
        for (int i = 0; i < failures.size(); i++) {
            FailureAnalysis a = analyses.get(i + 1);
            Console.print("KALAN TEST: " + failures.get(i).name()
                    + (a == null ? "" : "\n  Olasi neden: " + a.probableCause() + "\n  Nereye bak: " + a.whereToLook()));
        }
        Console.print("HATA ANALIZI BITTI. Rapor: hata-analizi.html");
    }

    private static GeminiClient gemini(Config config) {
        return new GeminiClient(config.geminiUrl(), config.geminiModels(), config.geminiApiKey(),
                config.geminiWaitSeconds(), config.users().values());
    }
}
