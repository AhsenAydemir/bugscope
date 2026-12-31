package com.bugscope.agent;

import com.bugscope.agent.TestReport.Outcome;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Rapordaki Deploy kutusu: sadece deploy gercekten bitince yesil olur. */
class ReportWriterTest {

    @TempDir
    Path dir;
    private ReportWriter writer;

    @BeforeEach
    void setUp() {
        writer = new ReportWriter(dir);
    }

    private void writeReport(Outcome outcome) {
        writer.writeTestReport(new TestReport(outcome, "", List.of(), List.of(), List.of(), List.of()),
                new RunSummary(new RunSummary.Commit("abc1234", "README <guncellendi>"), List.of(), null, ""),
                new Commentator.Comment("yorum", true));
    }

    private String html() throws IOException {
        return Files.readString(dir.resolve("ai-rapor.html"));
    }

    @Test
    void deployBitmedenYesilDegildir() throws IOException {
        writeReport(Outcome.GECTI);

        assertTrue(html().contains(SummarySections.DEPLOY_WAITING));
        assertFalse(html().contains(SummarySections.DEPLOY_DONE));
        assertTrue(html().contains("Commit mesajı: README &lt;guncellendi&gt;"));
    }

    @Test
    void deployGecinceYesilOlur() throws IOException {
        writeReport(Outcome.UYARI);

        writer.writeDeployResult(true);

        assertTrue(html().contains(SummarySections.DEPLOY_DONE));
        assertTrue(html().contains("Deploy tamamlandı"));
        assertFalse(html().contains("Sırada"));
    }

    @Test
    void deployKalincaKirmiziOlur() throws IOException {
        writeReport(Outcome.GECTI);

        writer.writeDeployResult(false);

        assertTrue(html().contains(SummarySections.DEPLOY_FAILED));
        assertFalse(html().contains(SummarySections.DEPLOY_DONE));
    }
}
