package com.bugscope.agent;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * Test edilecek uygulamayi ayri bir surec olarak acar ve kapatir.
 * Her acilista H2 veritabani sifirdan kurulur: senaryolar birbirinin verisini bozmaz.
 * PostgreSQL'e ve 8082'deki yayindaki uygulamaya dokunulmaz.
 */
class AppServer implements AutoCloseable {

    private static final Duration START_TIMEOUT = Duration.ofSeconds(120);
    /** Bos port ararken en fazla bu kadar port denenir. */
    private static final int PORT_TRIES = 30;

    private final Path jar;
    private int port;
    private final Path logFile;
    private Process process;

    /** @param firstPort bos port aramaya buradan baslanir (agent.properties, uygulama.port) */
    AppServer(Path projectDir, int firstPort, Path logFile) throws IOException {
        this.jar = findJar(projectDir.resolve("target"));
        this.port = firstPort;
        this.logFile = logFile;
        Runtime.getRuntime().addShutdownHook(new Thread(this::close)); // agent durursa uygulama acik kalmasin
    }

    private static Path findJar(Path target) throws IOException {
        if (Files.isDirectory(target)) {
            try (Stream<Path> files = Files.list(target)) {
                var jar = files.filter(f -> f.getFileName().toString().matches("bugscope-.*\\.jar")).findFirst();
                if (jar.isPresent()) {
                    return jar.get();
                }
            }
        }
        throw new IllegalStateException("Uygulamanın jar dosyası yok. Önce: mvnw package -DskipTests");
    }

    String url() {
        return "http://localhost:" + port;
    }

    /** Uygulama aciksa kapatir, temiz veriyle yeniden acar. */
    void restart() throws IOException, InterruptedException {
        close();
        // Windows, kapanan uygulamanin portunu hemen bosaltmayabilir. Bekleyip ayni portu denemek yerine siradaki bos porta gecilir.
        port = findFreePort(process == null ? port : port + 1);
        ProcessBuilder builder = new ProcessBuilder(List.of(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Xmx384m", "-jar", jar.toString(),
                "--server.port=" + port,
                "--spring.jpa.show-sql=false"));
        // Uygulamanin bu bilgilere ihtiyaci yok
        builder.environment().remove("GEMINI_API_KEY");
        builder.environment().remove("DB_PASSWORD");
        builder.environment().remove("SPRING_PROFILES_ACTIVE");
        builder.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.appendTo(logFile.toFile()));
        process = builder.start();
        waitUntilReady();
    }

    /** Verilen porttan yukari dogru ilk bos portu bulur. */
    static int findFreePort(int first) throws IOException {
        for (int candidate = first; candidate < first + PORT_TRIES; candidate++) {
            try (ServerSocket socket = new ServerSocket()) {
                socket.bind(new InetSocketAddress(candidate));
                return candidate;
            } catch (IOException e) {
                // dolu, siradakine bak
            }
        }
        throw new IOException(first + " ile " + (first + PORT_TRIES - 1) + " arasında boş port bulunamadı.");
    }

    private void waitUntilReady() throws IOException, InterruptedException {
        long deadline = System.nanoTime() + START_TIMEOUT.toNanos();
        while (System.nanoTime() < deadline) {
            if (!process.isAlive()) {
                throw new IOException("Uygulama açılırken kapandı. Log: " + logFile.getFileName());
            }
            if (isReady()) {
                return;
            }
            Thread.sleep(500);
        }
        throw new IOException("Uygulama " + START_TIMEOUT.toSeconds() + " saniyede açılmadı.");
    }

    private boolean isReady() {
        try {
            HttpURLConnection connection = (HttpURLConnection) URI.create(url() + "/login").toURL().openConnection();
            connection.setConnectTimeout(2000);
            connection.setReadTimeout(5000);
            return connection.getResponseCode() == 200;
        } catch (IOException e) {
            return false;
        }
    }

    @Override
    public void close() {
        if (process == null || !process.isAlive()) {
            return;
        }
        process.destroy();
        try {
            if (!process.waitFor(10, TimeUnit.SECONDS)) {
                process.destroyForcibly().waitFor(10, TimeUnit.SECONDS);
            }
        } catch (InterruptedException e) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
        }
    }
}
