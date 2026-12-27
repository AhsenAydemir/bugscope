package com.bugscope.agent;

import com.bugscope.agent.Step.Action;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ScenarioValidatorTest {

    private static final Step CHECK = new Step(Action.GORUNUR, "login-error", "");

    private final ScenarioValidator validator = new ScenarioValidator(Set.of("K1"), List.of("admin", "tester"));

    private boolean isValid(String rule, Step... steps) {
        return validator.findProblem(new Scenario(rule, "baslik", "neden", List.of(steps))).isEmpty();
    }

    @Test
    void dogruSenaryoKabulEdilir() {
        assertTrue(isValid("K1", new Step(Action.SAYFA_AC, "", "/bugs?status=OPEN"), CHECK));
    }

    @Test
    void uygulamaDisindakiAdresReddedilir() {
        assertFalse(isValid("K1", new Step(Action.SAYFA_AC, "", "https://example.com"), CHECK));
        assertFalse(isValid("K1", new Step(Action.SAYFA_AC, "", "//example.com"), CHECK));
    }

    @Test
    void kontrolAdimiOlmayanSenaryoReddedilir() {
        assertFalse(isValid("K1", new Step(Action.GIRIS, "", "admin")));
    }

    @Test
    void listedeOlmayanKuralVeKullaniciReddedilir() {
        assertFalse(isValid("K99", CHECK));
        assertFalse(isValid("K1", new Step(Action.GIRIS, "", "baskasi"), CHECK));
    }

    /** Gemini'ye ulasilamayinca kullanilacak dosya her zaman gecerli olmali. */
    @Test
    void yedekSenaryolarGecerlidir() throws IOException {
        Set<String> rules = ScenarioPlanner.ruleIds(Files.readString(Path.of("kurallar.md")));
        ScenarioValidator real = new ScenarioValidator(rules, List.of("admin", "developer", "tester"));
        List<Scenario> backup = ScenarioPlanner.readBackupScenarios(Path.of("yedek-senaryolar.json"));

        assertEquals(28, rules.size());
        assertEquals(3, backup.size());
        backup.forEach(s -> assertTrue(real.findProblem(s).isEmpty(), s.title()));
    }
}
