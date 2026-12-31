package com.bugscope.agent;

import com.bugscope.agent.RunSummary.Coverage;
import com.bugscope.agent.RunSummary.PackageCoverage;
import com.bugscope.agent.RunSummary.TestGroup;
import com.bugscope.agent.ScenarioResult.Verdict;

import java.util.List;

/** Raporun sayi bolumleri: genel yorum, asama seridi ve JaCoCo kapsami. */
class SummarySections {

    /** Bundan dusuk kapsam sari gosterilir. Sadece renk, build'i etkilemez. */
    private static final int LOW_COVERAGE = 80;
    private static final int LONG_MESSAGE = 60;

    /** Rapor deploy'dan once yazilir. Deploy bitince ReportWriter.writeDeployResult bunu digerlerinden biriyle degistirir. */
    static final String DEPLOY_WAITING = stage("sirada kod", "Deploy", "Sırada", "bu rapordan sonra başlar");
    static final String DEPLOY_DONE = stage("gecti kod", "Deploy", "Yayında", "uygulama açıldı ve çalışıyor");
    static final String DEPLOY_FAILED = stage("kaldi kod", "Deploy", "Başarısız", "yeni sürüm yayına alınamadı");

    static String comment(Commentator.Comment comment) {
        return "<div class=\"yorum\"><h2>" + (comment.byAi() ? "Yapay zekânın genel yorumu" : "Kısa özet") + "</h2>\n<p>"
                + ReportWriter.esc(comment.text()) + "</p></div>\n";
    }

    /** Commit'ten deploy'a asamalar. */
    static void appendStages(StringBuilder html, TestReport report, RunSummary summary) {
        html.append("<h2>Bu çalışmada ne oldu</h2>\n<ol class=\"hat\">\n");
        if (summary.commit() != null) {
            String message = summary.commit().message();
            appendStage(html, "gecti kod", "Commit", summary.commit().id(), "Commit mesajı: "
                    + (message.length() > LONG_MESSAGE ? message.substring(0, LONG_MESSAGE).strip() + "…" : message));
        }
        for (TestGroup group : summary.tests()) {
            boolean ok = group.failed() == 0;
            appendStage(html, ok ? "gecti" : "kaldi", group.name(), String.valueOf(ok ? group.passed() : group.failed()),
                    (ok ? "test geçti, " : "test kaldı, ") + duration(group.seconds()));
        }
        appendAgentStage(html, report);
        if (report.outcome() == TestReport.Outcome.KALDI) {
            appendStage(html, "sirada kod", "Deploy", "Yapılmadı", "pipeline burada durdu");
        } else {
            html.append(DEPLOY_WAITING);
        }
        html.append("</ol>\n");
        if (!summary.comparison().isEmpty()) {
            html.append("<p class=\"fark\"><b>Önceki çalışmaya göre:</b> ").append(ReportWriter.esc(summary.comparison())).append(".</p>\n");
        }
    }

    private static void appendAgentStage(StringBuilder html, TestReport report) {
        List<ScenarioResult> results = report.allResults();
        long broken = results.stream().filter(r -> r.verdict() == Verdict.RULE_BROKEN).count();
        long passed = results.stream().filter(r -> r.last().isPassed()).count();
        switch (report.outcome()) {
            case GECTI -> appendStage(html, "gecti", "AI Agent", String.valueOf(passed), "yeni test geçti");
            case UYARI -> appendStage(html, "uyari", "AI Agent", String.valueOf(passed),
                    report.backup().isEmpty() ? "yeni test geçti, bazıları sonuç vermedi" : "hazır test geçti");
            case KALDI -> appendStage(html, "kaldi", "AI Agent", String.valueOf(broken > 0 ? broken : results.size() - passed),
                    broken > 0 ? "kural bozuk" : "test sonuç vermedi");
        }
    }

    private static void appendStage(StringBuilder html, String css, String name, String value, String note) {
        html.append(stage(css, name, value, note));
    }

    private static String stage(String css, String name, String value, String note) {
        return "<li class=\"" + css + "\"><b>" + name + "</b><strong>" + ReportWriter.esc(value)
                + "</strong><span class=\"soluk\">" + ReportWriter.esc(note) + "</span></li>\n";
    }

    static void appendCoverage(StringBuilder html, Coverage coverage) {
        if (coverage == null) {
            return;
        }
        html.append("<h2>Testler kodun ne kadarını çalıştırdı (JaCoCo)</h2>\n<div class=\"kapsam\">\n<div class=\"oran\"><i>%")
                .append(coverage.instructions()).append("</i>\n<p><b>Kod kapsamı</b><span class=\"soluk\">Unit, integration ve E2E testleri birlikte</span></p>\n<p><b>%")
                .append(coverage.branches()).append(" dallar</b><span class=\"soluk\">if / else yollarının denenen kısmı</span></p></div>\n<ul>\n");
        for (PackageCoverage p : coverage.packages()) {
            html.append(p.percent() < LOW_COVERAGE ? "<li class=\"zayif\">" : "<li>").append("<b>").append(ReportWriter.esc(p.label()))
                    .append("</b><span class=\"soluk\">").append(ReportWriter.esc(p.name())).append("</span><progress max=\"100\" value=\"")
                    .append(p.percent()).append("\"></progress><strong>%").append(p.percent()).append("</strong></li>\n");
        }
        // Jenkins'te iki rapor da ayni build'in dosyalari arasinda durur, goreli adres calisir
        html.append("</ul>\n</div>\n<p class=\"fark\"><a href=\"../../../target/site/jacoco/index.html\">JaCoCo raporunun tamamını aç</a></p>\n");
    }

    /** Ornek: "18 sn" veya "1 dk 31 sn" */
    static String duration(double seconds) {
        long total = Math.max(1, Math.round(seconds));
        return total < 60 ? total + " sn" : total / 60 + " dk " + total % 60 + " sn";
    }
}
