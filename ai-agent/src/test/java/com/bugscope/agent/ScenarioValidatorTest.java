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

    private final ScenarioValidator validator = new ScenarioValidator(Set.of("K1", "K27"), List.of("admin", "tester"),
            new Preconditions("- K27: Kapalı (CLOSED) hata [ön koşul: CLOSED]"));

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

    /** Jenkins #13: K27 kapali hata icindi ama senaryo cozulmus (RESOLVED) hatada denenmisti. */
    @Test
    void onKosuluKontrolEtmeyenSenaryoReddedilir() {
        Step isClosed = new Step(Action.METIN_ICERIR, "bug-status-text", "CLOSED");
        Step noForm = new Step(Action.GORUNMEZ, "severity-form", "");

        assertFalse(isValid("K27", noForm));
        assertFalse(isValid("K27", noForm, isClosed), "durum kontrolu once gelmeli");
        assertTrue(isValid("K27", isClosed, noForm));
    }

    /** Gemini'ye ulasilamayinca kullanilacak dosya her zaman gecerli olmali. */
    @Test
    void yedekSenaryolarGecerlidir() throws IOException {
        String text = Files.readString(Path.of("kurallar.md"));
        Set<String> rules = ScenarioPlanner.ruleIds(text);
        ScenarioValidator real = new ScenarioValidator(rules, List.of("admin", "developer", "tester"),
                new Preconditions(text));
        List<Scenario> backup = ScenarioPlanner.readBackupScenarios(Path.of("yedek-senaryolar.json"));

        assertEquals(29, rules.size());
        assertEquals(3, backup.size());
        backup.forEach(s -> assertTrue(real.findProblem(s).isEmpty(), s.title()));
    }
}
