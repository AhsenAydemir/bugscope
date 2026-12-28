package com.bugscope.agent;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Gercek Gemini yerine bilgisayarda acilan sahte bir sunucu kullanilir. */
class GeminiClientTest {

    private static final String OK = """
            {"candidates":[{"content":{"parts":[{"text":"dusunce","thought":true},{"text":"{\\"cevap\\":\\"tamam\\"}"}]}}]}""";

    private record Reply(int code, String body) {
    }

    private final Deque<Reply> replies = new ArrayDeque<>();
    private final List<String> askedModels = new ArrayList<>();
    private int requestCount;
    private String lastBody;
    private String lastKey;
    private HttpServer server;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            requestCount++;
            askedModels.add(exchange.getRequestURI().getPath().replaceAll(".*/models/|:.*", ""));
            lastBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            lastKey = exchange.getRequestHeaders().getFirst("x-goog-api-key");
            Reply reply = replies.poll();
            byte[] bytes = reply.body().getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(reply.code(), bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private GeminiClient client() {
        return client("model");
    }

    private GeminiClient client(String... models) {
        return new GeminiClient("http://localhost:" + server.getAddress().getPort(), List.of(models), "anahtar",
                List.of(0, 0), List.of("gizli123"));
    }

    @Test
    void cevapJsonOlarakOkunur() throws Exception {
        replies.add(new Reply(200, OK));

        assertEquals("tamam", client().ask("soru", "{}").path("cevap").asString());
        assertEquals("anahtar", lastKey);
    }

    @Test
    void sifrelerGeminiyeGonderilmez() throws Exception {
        replies.add(new Reply(200, OK));

        client().ask("tester sifresi gizli123", "{}");

        assertFalse(lastBody.contains("gizli123"));
        assertTrue(lastBody.contains("***"));
    }

    @Test
    void geciciHatadaTekrarDener() throws Exception {
        replies.add(new Reply(503, "{}"));
        replies.add(new Reply(200, OK));

        assertEquals("tamam", client().ask("soru", "{}").path("cevap").asString());
        assertEquals(2, requestCount);
    }

    @Test
    void sinirDoluncaUcDenemedenSonraVazgecer() {
        for (int i = 0; i < 3; i++) {
            replies.add(new Reply(429, "{}"));
        }
        GeminiClient client = client();

        assertThrows(GeminiUnavailableException.class, () -> client.ask("soru", "{}"));
        assertEquals(3, requestCount);
    }

    @Test
    void yanlisAnahtardaTekrarDenemez() {
        replies.add(new Reply(400, "{\"error\":{\"message\":\"API key not valid\"}}"));
        GeminiClient client = client();

        var e = assertThrows(GeminiConfigException.class, () -> client.ask("soru", "{}"));
        assertTrue(e.getMessage().contains("API key not valid"));
        assertEquals(1, requestCount);
    }

    @Test
    void modelMesgulseSiradakiModeleSorar() throws Exception {
        replies.add(new Reply(503, "{}"));
        replies.add(new Reply(200, OK));
        replies.add(new Reply(200, OK));
        GeminiClient client = client("birinci", "ikinci");

        client.ask("soru", "{}");
        client.ask("soru 2", "{}"); // ikinci soru dogrudan cevap veren modele gider

        assertEquals(List.of("birinci", "ikinci", "ikinci"), askedModels);
    }

    @Test
    void kapaliModelBirDahaDenenmez() throws Exception {
        replies.add(new Reply(404, "{}"));
        replies.add(new Reply(503, "{}"));
        replies.add(new Reply(200, OK));

        client("kapali", "acik").ask("soru", "{}");

        assertEquals(List.of("kapali", "acik", "acik"), askedModels);
    }

    @Test
    void googleinMesajiRaporaGider() {
        for (int i = 0; i < 3; i++) {
            replies.add(new Reply(503, "{\"error\":{\"message\":\"high demand anahtar\"}}"));
        }
        GeminiClient client = client();

        var e = assertThrows(GeminiUnavailableException.class, () -> client.ask("soru", "{}"));
        assertTrue(e.getMessage().contains("high demand ***"), "mesaj var, anahtar yok");
    }

    @Test
    void anahtarYoksaBaslamaz() {
        assertThrows(GeminiConfigException.class,
                () -> new GeminiClient("http://localhost", List.of("model"), " ", List.of(), List.of()));
    }
}
