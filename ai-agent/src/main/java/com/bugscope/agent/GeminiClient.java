package com.bugscope.agent;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Gemini'ye soru gonderir, cevabi JSON olarak alir.
 * Cevabin sekli (schema) istekte belirtilir; boylece program cevabi kesin olarak okuyabilir.
 */
public class GeminiClient {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Duration ANSWER_TIMEOUT = Duration.ofSeconds(120);
    /** Bir soru icin butun denemelerin toplam suresi; Jenkins asamasi zaman asimina ugramasin. */
    private static final Duration TOTAL_TIMEOUT = Duration.ofMinutes(4);
    private static final Duration MIN_TIMEOUT = Duration.ofSeconds(10);

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    private final String baseUrl;
    /** Sirayla denenecek modeller. Cevap veren model basa gecer, sonraki soru once ona sorulur. */
    private final List<String> models;
    private final String apiKey;
    private final List<Integer> waitSeconds;
    private final Collection<String> secrets;

    /**
     * @param waitSeconds turlar arasi beklemeler; 2 deger = her model en fazla 3 kez denenir
     * @param secrets     metinlerden silinecek sifreler
     */
    public GeminiClient(String baseUrl, List<String> models, String apiKey, List<Integer> waitSeconds,
                        Collection<String> secrets) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new GeminiConfigException("GEMINI_API_KEY bulunamadı. Jenkins'te gemini-api-key kaydını kontrol et.");
        }
        this.baseUrl = baseUrl;
        this.models = new ArrayList<>(models);
        this.apiKey = apiKey.trim();
        this.waitSeconds = waitSeconds;
        this.secrets = secrets;
    }

    public JsonNode ask(String prompt, String schemaJson) throws GeminiUnavailableException {
        return ask(prompt, schemaJson, TOTAL_TIMEOUT);
    }

    /**
     * Model mesgulse hemen siradaki modele gecer; hepsi mesgulse biraz bekleyip bastan baslar.
     *
     * @param totalTimeout butun denemelerin toplam suresi
     */
    public JsonNode ask(String prompt, String schemaJson, Duration totalTimeout) throws GeminiUnavailableException {
        String body = body(mask(prompt), schemaJson);
        long deadline = System.nanoTime() + totalTimeout.toNanos();
        String lastError = "";
        for (int round = 0; round <= waitSeconds.size(); round++) {
            if (round > 0) {
                sleep(waitSeconds.get(round - 1));
            }
            for (String model : List.copyOf(models)) {
                Duration left = Duration.ofNanos(deadline - System.nanoTime());
                if (left.compareTo(MIN_TIMEOUT) < 0) {
                    throw new GeminiUnavailableException(lastError);
                }
                try {
                    HttpResponse<String> response = send(model, body, left.compareTo(ANSWER_TIMEOUT) < 0 ? left : ANSWER_TIMEOUT);
                    int code = response.statusCode();
                    if (code == 200) {
                        JsonNode answer = answer(response.body());
                        models.remove(model);
                        models.addFirst(model);
                        Console.print("  Cevap veren model: " + model);
                        return answer;
                    }
                    String detail = " (HTTP " + code + "). Google'ın mesajı: " + errorMessage(response.body());
                    if (code != 429 && code < 500) {
                        // 400/401/403/404: bu modeli tekrar denemek ise yaramaz
                        lastError = "Gemini isteği reddetti" + detail;
                        models.remove(model);
                        if (models.isEmpty()) {
                            throw new GeminiConfigException(lastError);
                        }
                    } else {
                        lastError = (code == 429 ? "Gemini'nin ücretsiz kullanım sınırı doldu" : "Gemini şu anda yoğun") + detail;
                    }
                } catch (IOException e) {
                    lastError = "Gemini'ye bağlanılamadı (" + e.getClass().getSimpleName() + ")";
                } catch (IllegalAnswerException e) {
                    lastError = e.getMessage();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new GeminiUnavailableException("Bekleme yarıda kesildi");
                }
                Console.print("  " + model + ", deneme " + (round + 1) + ": " + lastError);
            }
        }
        throw new GeminiUnavailableException(lastError);
    }

    private HttpResponse<String> send(String model, String body, Duration timeout) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/models/" + model + ":generateContent"))
                .timeout(timeout)
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", apiKey) // adres satirina yazilmaz, loglara dusmesin
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static String body(String prompt, String schemaJson) {
        return JSON.writeValueAsString(Map.of(
                "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", prompt)))),
                "generationConfig", Map.of("responseFormat", Map.of("text", Map.of(
                        "mimeType", "APPLICATION_JSON",
                        "schema", JSON.readTree(schemaJson))))));
    }

    /** Gemini'nin zarfini acar: candidates[0].content.parts[].text icindeki JSON'u okur. */
    private static JsonNode answer(String responseBody) {
        try {
            JsonNode candidate = JSON.readTree(responseBody).path("candidates").path(0);
            StringBuilder text = new StringBuilder();
            for (JsonNode part : candidate.path("content").path("parts")) {
                if (!part.path("thought").asBoolean(false)) {
                    text.append(part.path("text").asString(""));
                }
            }
            if (text.isEmpty()) {
                throw new IllegalAnswerException("Gemini boş cevap verdi (" + candidate.path("finishReason").asString("?") + ")");
            }
            return JSON.readTree(text.toString());
        } catch (JacksonException e) {
            throw new IllegalAnswerException("Gemini'nin cevabı okunamadı (bozuk JSON)");
        }
    }

    private String errorMessage(String responseBody) {
        try {
            return JSON.readTree(responseBody).path("error").path("message").asString("açıklama yok")
                    .replace(apiKey, "***").strip().replaceFirst("\\.$", ""); // nokta cumle sonunda zaten konuyor
        } catch (JacksonException e) {
            return "açıklama yok";
        }
    }

    private String mask(String text) {
        String result = text;
        for (String secret : secrets) {
            result = result.replace(secret, "***");
        }
        return result;
    }

    private static void sleep(int seconds) throws GeminiUnavailableException {
        try {
            Thread.sleep(Duration.ofSeconds(seconds));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new GeminiUnavailableException("Bekleme yarıda kesildi");
        }
    }

    private static class IllegalAnswerException extends RuntimeException {
        IllegalAnswerException(String message) {
            super(message);
        }
    }
}
