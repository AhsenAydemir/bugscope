package com.bugscope.agent;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.stream.Stream;

/** agent.properties dosyasindaki ayarlar ve klasor yollari. */
public class Config {

    private final Path agentDir;
    private final Properties properties = new Properties();

    public Config(Path agentDir) throws IOException {
        this.agentDir = agentDir.toAbsolutePath().normalize();
        try (Reader reader = Files.newBufferedReader(this.agentDir.resolve("agent.properties"), StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
    }

    /** Once komut satirindaki -D degerine, yoksa agent.properties dosyasina bakar. */
    private String get(String key) {
        String value = System.getProperty(key, properties.getProperty(key));
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("agent.properties icinde eksik ayar: " + key);
        }
        return value.trim();
    }

    public String geminiUrl() {
        return get("gemini.url");
    }

    public List<String> geminiModels() {
        return Stream.of(get("gemini.model").split(",")).map(String::trim).toList();
    }

    /** Anahtar sadece ortam degiskeninden gelir; dosyada veya kodda durmaz. */
    public String geminiApiKey() {
        return System.getenv("GEMINI_API_KEY");
    }

    public List<Integer> geminiWaitSeconds() {
        return Stream.of(get("gemini.bekleme").split(",")).map(s -> Integer.parseInt(s.trim())).toList();
    }

    public int appPort() {
        return Integer.parseInt(get("uygulama.port"));
    }

    public int maxScenarios() {
        return Integer.parseInt(get("en.fazla.senaryo"));
    }

    /** Demo kullanici adi -> sifre. */
    public Map<String, String> users() {
        Map<String, String> users = new LinkedHashMap<>();
        for (String name : List.of("admin", "developer", "tester")) {
            users.put(name, get("kullanici." + name));
        }
        return users;
    }

    public Path agentDir() {
        return agentDir;
    }

    public Path projectDir() {
        return agentDir.getParent();
    }

    public Path reportDir() {
        return agentDir.resolve("target").resolve("ai-rapor");
    }
}
