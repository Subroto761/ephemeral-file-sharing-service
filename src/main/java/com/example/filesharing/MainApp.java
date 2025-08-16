package com.example.filesharing;

import io.javalin.Javalin;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class MainApp {
    public static final Map<String, FileMetadata> fileStore = new ConcurrentHashMap<>();
    public static final String UPLOAD_DIR = "/app/uploads";

    public static void main(String[] args) {
        startCleanupScheduler();
        Javalin app = Javalin.create(config -> {
            config.http.maxRequestSize = 100_000_000; 
        }).start(7070);

        System.out.println("Server started on port 7070.");
        System.out.println("Upload files to http://localhost:7070/upload");

        app.post("/upload", FileHandler::upload);
        app.get("/view/{id}", FileHandler::view);
        app.get("/confirm-download/{id}", FileHandler::confirmAndDownload);
    }

    private static void startCleanupScheduler() {
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        scheduler.scheduleAtFixedRate(FileHandler::cleanupExpiredFiles, 1, 1, TimeUnit.HOURS);
    }
}