package com.example.filesharing;

import io.javalin.Javalin;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Entry point. All settings come from environment variables so the same
 * image runs locally, in Docker Compose, or on a container platform.
 *
 *   PORT              HTTP port (default 7070)
 *   UPLOAD_DIR        where files are stored (default ./uploads)
 *   FILE_TTL_HOURS    hours before an unclaimed file expires (default 24)
 *   MAX_UPLOAD_MB     maximum upload size in MB (default 100)
 */
public class MainApp {

    public static void main(String[] args) throws Exception {
        int port = intEnv("PORT", 7070);
        Path uploadDir = Path.of(env("UPLOAD_DIR", "uploads"));
        Duration ttl = Duration.ofHours(intEnv("FILE_TTL_HOURS", 24));
        long maxBytes = intEnv("MAX_UPLOAD_MB", 100) * 1_000_000L;

        Files.createDirectories(uploadDir);
        FileStore store = new FileStore(uploadDir, ttl);

        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        scheduler.scheduleAtFixedRate(store::purgeExpired, 1, 1, TimeUnit.HOURS);

        createApp(store, maxBytes).start(port);
    }

    /** Builds the Javalin app without starting it, so tests can run it on any port. */
    public static Javalin createApp(FileStore store, long maxUploadBytes) {
        FileHandler handler = new FileHandler(store);
        Javalin app = Javalin.create(config -> config.http.maxRequestSize = maxUploadBytes);

        app.get("/health", ctx -> ctx.result("ok"));
        app.post("/upload", handler::upload);
        app.get("/view/{id}", handler::view);
        app.get("/download/{id}", handler::download);
        return app;
    }

    private static String env(String key, String fallback) {
        String value = System.getenv(key);
        return value == null || value.isBlank() ? fallback : value;
    }

    private static int intEnv(String key, int fallback) {
        return Integer.parseInt(env(key, String.valueOf(fallback)));
    }
}
