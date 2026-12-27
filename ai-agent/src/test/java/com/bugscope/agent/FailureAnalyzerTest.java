package com.bugscope.agent;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FailureAnalyzerTest {

    @TempDir
    Path projectDir;

    @Test
    void sadeceKalanTestlerOkunur() throws IOException {
        Path dir = Files.createDirectories(projectDir.resolve("target/surefire-reports"));
        Files.writeString(dir.resolve("TEST-com.bugscope.OrnekTest.xml"), """
                <testsuite>
                  <testcase classname="com.bugscope.OrnekTest" name="gecen"/>
                  <testcase classname="com.bugscope.OrnekTest" name="kalan">
                    <failure message="expected: 1 but was: 2">OrnekTest.java:10</failure>
                    <system-out>son log satiri</system-out>
                  </testcase>
                  <testcase classname="com.bugscope.OrnekTest" name="hataVeren"><error>NullPointerException</error></testcase>
                </testsuite>""");

        List<FailedTest> failures = FailureAnalyzer.readFailures(projectDir);

        assertEquals(2, failures.size());
        assertEquals(new FailedTest("OrnekTest.kalan", "expected: 1 but was: 2", "OrnekTest.java:10", "son log satiri"),
                failures.getFirst());
        assertEquals("OrnekTest.hataVeren", failures.get(1).name());
    }

    @Test
    void raporYoksaListeBostur() throws IOException {
        assertTrue(FailureAnalyzer.readFailures(projectDir).isEmpty());
    }
}
