package com.bugscope.agent;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Gemini az veya hatali senaryo yazarsa bir kez daha sorulur. Gemini sahtedir. */
class ScenarioPlannerTest {

    /** Jenkins #14: tek senaryo geldi, onda da kontrol adimi yoktu. */
    private static final String ONLY_BROKEN = answer(scenario("K27", "TIKLA"));
    private static final String THREE_GOOD =
            answer(scenario("K8", "GORUNUR"), scenario("K9", "GORUNUR"), scenario("K10", "GORUNUR"));

    private final Deque<String> answers = new ArrayDeque<>();
    private final List<String> prompts = new ArrayList<>();

    private static String scenario(String rule, String action) {
        return """
                {"kural":"%1$s","baslik":"Test %1$s","neden":"n","adimlar":[{"islem":"%2$s","hedef":"x","deger":""}]}"""
                .formatted(rule, action);
    }

    private static String answer(String... scenarios) {
        return "{\"eksikler\":[{\"kural\":\"K27\",\"aciklama\":\"a\",\"oncelik\":\"YUKSEK\"}],\"senaryolar\":["
                + String.join(",", scenarios) + "]}";
    }

    private Plan plan(String... geminiAnswers) throws Exception {
        answers.addAll(List.of(geminiAnswers));
        GeminiClient gemini = new GeminiClient("", List.of(), "sahte", List.of(), List.of()) {
            @Override
            public JsonNode ask(String prompt, String schemaJson) throws GeminiUnavailableException {
                prompts.add(prompt);
                if (answers.isEmpty()) {
                    throw new GeminiUnavailableException("sinir doldu");
                }
                return JsonMapper.builder().build().readTree(answers.remove());
            }
        };
        return new ScenarioPlanner(gemini, new Config(Path.of("").toAbsolutePath())).plan("harita");
    }

    @Test
    void ucSenaryoUygunsaIkinciSoruSorulmaz() throws Exception {
        assertEquals(3, plan(THREE_GOOD).scenarios().size());
        assertEquals(1, prompts.size());
    }

    @Test
    void hataliSenaryodaNedeniSoylenipBirKezDahaSorulur() throws Exception {
        Plan plan = plan(ONLY_BROKEN, THREE_GOOD);

        assertEquals(3, plan.scenarios().size());
        assertEquals(1, plan.gaps().size());
        assertEquals(2, prompts.size());
        assertTrue(prompts.getLast().contains("Senaryoda hiç kontrol adımı yok"));
    }

    @Test
    void ikinciCevapDaHataliysaUcuncuKezSorulmaz() throws Exception {
        Plan plan = plan(ONLY_BROKEN, ONLY_BROKEN);

        assertTrue(plan.scenarios().isEmpty());
        assertEquals(1, plan.rejected().size());
        assertEquals(2, prompts.size());
    }

    @Test
    void ikinciCevapGelmezseEldekilerKullanilir() throws Exception {
        assertEquals(1, plan(answer(scenario("K8", "GORUNUR"))).scenarios().size());
        assertEquals(2, prompts.size());
    }
}
