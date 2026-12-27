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

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    private final URI uri;
    private final String apiKey;
    private final List<Integer> waitSeconds;
    private final Collection<String> secrets;

    /**
     * @param waitSeconds denemeler arasi beklemeler; 2 deger = toplam 3 deneme
     * @param secrets     metinlerden silinecek sifreler
     */
    public GeminiClient(String baseUrl, String model, String apiKey, List<Integer> waitSeconds,
                        Collection<String> secrets) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new GeminiConfigException("GEMINI_API_KEY bulunamadı. Jenkins'te gemini-api-key kaydını kontrol et.");
        }
        this.uri = URI.create(baseUrl + "/models/" + model + ":generateContent");
        this.apiKey = apiKey.trim();
        this.waitSeconds = waitSeconds;
        this.secrets = secrets;
    }

    public JsonNode ask(String prompt, String schemaJson) throws GeminiUnavailableException {
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(ANSWER_TIMEOUT)
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", apiKey) // adres satirina yazilmaz, loglara dusmesin
                .POST(HttpRequest.BodyPublishers.ofString(body(mask(prompt), schemaJson)))
                .build();

        String lastError = "";
        for (int attempt = 0; attempt <= waitSeconds.size(); attempt++) {
            if (attempt > 0) {
                sleep(waitSeconds.get(attempt - 1));
            }
            try {
                HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
                int code = response.statusCode();
                if (code == 200) {
                    return answer(response.body());
                }
                if (code != 429 && code < 500) {
                    // 400/401/403/404: tekrar denemek ise yaramaz, ayar duzeltilmeli
                    throw new GeminiConfigException("Gemini isteği reddetti (HTTP " + code + "): "
                            + errorMessage(response.body()));
                }
                lastError = code == 429 ? "ücretsiz kullanım sınırı doldu (HTTP 429)" : "Gemini hata verdi (HTTP " + code + ")";
            } catch (IOException e) {
                lastError = "Gemini'ye bağlanılamadı (" + e.getClass().getSimpleName() + ")";
            } catch (IllegalAnswerException e) {
                lastError = e.getMessage();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new GeminiUnavailableException("Bekleme yarıda kesildi");
            }
            Console.print("  Gemini denemesi " + (attempt + 1) + ": " + lastError);
        }
        throw new GeminiUnavailableException(lastError);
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

    private static String errorMessage(String responseBody) {
        try {
            return JSON.readTree(responseBody).path("error").path("message").asString("açıklama yok");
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
