package com.bugscope.agent;

import com.bugscope.agent.RunSummary.PackageCoverage;
import com.bugscope.agent.RunSummary.TestGroup;
import com.bugscope.agent.TestReport.Outcome;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Rapordaki sayilar Maven ve JaCoCo dosyalarindan dogru okunuyor mu? */
class RunSummaryReaderTest {

    private static final TestReport REPORT = new TestReport(Outcome.GECTI, "",
            List.of(new Gap("K1", "a", "ORTA")), List.of(), List.of(), List.of());

    @TempDir
    Path projectDir;
    private RunSummaryReader reader;

    @BeforeEach
    void setUp() {
        reader = new RunSummaryReader(projectDir, projectDir.resolve("onceki.properties"));
    }

    private void writeSuite(String file, int tests, int failures, int skipped) throws IOException {
        Path path = projectDir.resolve("target").resolve(file);
        Files.createDirectories(path.getParent());
        Files.writeString(path, "<testsuite tests=\"%d\" failures=\"%d\" errors=\"0\" skipped=\"%d\" time=\"1.5\"/>"
                .formatted(tests, failures, skipped));
    }

    @Test
    void testlerTurlerineGoreSayilir() throws IOException {
        writeSuite("surefire-reports/TEST-a.ATest.xml", 5, 0, 0);
        writeSuite("surefire-reports/TEST-a.BTest.xml", 4, 1, 1);
        writeSuite("failsafe-reports/TEST-a.CIT.xml", 3, 0, 0);
        writeSuite("failsafe-reports/TEST-a.DE2E.xml", 2, 0, 0);

        RunSummary summary = reader.read(REPORT);

        assertEquals(List.of(new TestGroup("Unit", 7, 1, 3), new TestGroup("Integration", 3, 0, 1.5),
                new TestGroup("E2E", 2, 0, 1.5)), summary.tests());
        assertEquals(12, summary.passedTests());
    }

    @Test
    void kapsamAsagiYuvarlanirVeKucukPaketGosterilmez() throws IOException {
        Path csv = projectDir.resolve("target/site/jacoco/jacoco.csv");
        Files.createDirectories(csv.getParent());
        Files.writeString(csv, """
                GROUP,PACKAGE,CLASS,INSTRUCTION_MISSED,INSTRUCTION_COVERED,BRANCH_MISSED,BRANCH_COVERED
                bugscope,com.bugscope.web,A,10,30,1,2
                bugscope,com.bugscope.service,B,0,60,0,3
                bugscope,com.bugscope,Main,5,3,0,0
                """);

        RunSummary summary = reader.read(REPORT);

        assertEquals(86, summary.coverage().instructions()); // 93 / 108 = 86,1
        assertEquals(83, summary.coverage().branches());     // 5 / 6 = 83,3
        assertEquals(List.of(new PackageCoverage("service", 100), new PackageCoverage("web", 75)), summary.coverage().packages());
        assertEquals("web", summary.weakest().findFirst().orElseThrow().name());
    }

    @Test
    void oncekiCalismaylaKarsilastirilir() throws IOException {
        writeSuite("surefire-reports/TEST-a.ATest.xml", 5, 0, 0);
        assertEquals("", reader.read(REPORT).comparison());

        writeSuite("surefire-reports/TEST-a.ATest.xml", 8, 0, 0);
        assertEquals("test sayısı 3 arttı, bulunan eksik sayısı aynı", reader.read(REPORT).comparison());
    }

    @Test
    void dosyalarYoksaRaporYineYazilabilir() {
        RunSummary summary = reader.read(REPORT);

        assertTrue(summary.tests().isEmpty());
        assertNull(summary.coverage());
        assertEquals(0, summary.weakest().count());
    }
}
