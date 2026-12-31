package com.bugscope.agent;

import com.bugscope.agent.RunSummary.Coverage;
import com.bugscope.agent.RunSummary.PackageCoverage;
import com.bugscope.agent.RunSummary.TestGroup;
import com.bugscope.agent.TestReport.Outcome;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Genel yorum: yapay zekanin yorumu kontrol edilir, yoksa sayilardan ozet yazilir. Gemini sahtedir. */
class CommentatorTest {

    private static final RunSummary SUMMARY = new RunSummary(null, List.of(new TestGroup("Unit", 66, 0, 5)),
            new Coverage(90, 84, List.of(new PackageCoverage("web", 75))), "");
    private static final List<Gap> GAPS = List.of(new Gap("K5", "Kısa şifre denenmemiş", "ORTA"));

    private boolean asked;

    private Commentator.Comment comment(String answer, List<Gap> gaps) {
        GeminiClient gemini = new GeminiClient("", List.of(), "sahte", List.of(), List.of()) {
            @Override
            public JsonNode ask(String prompt, String schemaJson, Duration totalTimeout) throws GeminiUnavailableException {
                asked = true;
                if (answer == null) {
                    throw new GeminiUnavailableException("sinir doldu");
                }
                return JsonMapper.builder().build().valueToTree(Map.of("yorum", answer));
            }
        };
        return new Commentator(gemini).comment(
                new TestReport(Outcome.GECTI, "", gaps, List.of(), List.of(), List.of()), SUMMARY);
    }

    @Test
    void yapayZekaninYorumuKullanilir() {
        String text = "66 test geçti, kapsam %90.";

        assertEquals(new Commentator.Comment(text, true), comment(text, GAPS));
    }

    @Test
    void uydurmaSayiIcerenYorumKullanilmaz() {
        Commentator.Comment comment = comment("Kapsam %97, harika.", GAPS);

        assertFalse(comment.byAi());
        assertTrue(comment.text().contains("%90"));
    }

    @Test
    void cevapYoksaOzetSayilardanYazilir() {
        Commentator.Comment comment = comment(null, GAPS);

        assertFalse(comment.byAi());
        assertTrue(comment.text().contains("66 test geçti") && comment.text().contains("%75"));
    }

    @Test
    void yapayZekaBastanBeriYoksaBirDahaBeklenmez() {
        assertFalse(comment("yorum", List.of()).byAi());
        assertFalse(asked);
    }
}
