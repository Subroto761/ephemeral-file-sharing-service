package com.example.filesharing;

import io.javalin.http.Context;
import io.javalin.http.UploadedFile;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

public class FileHandler {

    public static void upload(Context ctx) throws Exception {
        UploadedFile uploadedFile = ctx.uploadedFile("file");
        if (uploadedFile == null) {
            ctx.status(400).result("No file uploaded");
            return;
        }

        String id = UUID.randomUUID().toString();
        Path destPath = Path.of(MainApp.UPLOAD_DIR, id);

        try (InputStream inputStream = uploadedFile.content()) {
            Files.copy(inputStream, destPath, StandardCopyOption.REPLACE_EXISTING);
        }

        Instant expiration = Instant.now().plus(24, ChronoUnit.HOURS);
        FileMetadata metadata = new FileMetadata(id, uploadedFile.filename(), expiration, 1);
        MainApp.fileStore.put(id, metadata);

        String viewUrl = ctx.scheme() + "://" + ctx.host() + "/view/" + id;
        ctx.status(201).json("{\"url\": \"" + viewUrl + "\"}");
    }

    public static void view(Context ctx) {
        String id = ctx.pathParam("id");
        FileMetadata metadata = MainApp.fileStore.get(id);

        if (metadata == null || isExpired(metadata)) {
            if (metadata != null) deleteFileAndMeta(metadata);
            ctx.status(404).result("File not found or has expired.");
            return;
        }

        String html = "<html><body>"
            + "<h1>Download Confirmation</h1>"
            + "<p>File: " + metadata.originalFilename + "</p>"
            + "<p><b>This file will be deleted after you download it.</b></p>"
            + "<a href='/confirm-download/" + id + "'><button>Download Now</button></a>"
            + "</body></html>";
        ctx.html(html);
    }

    public static void confirmAndDownload(Context ctx) throws Exception {
        String id = ctx.pathParam("id");
        FileMetadata metadata = MainApp.fileStore.get(id);

        if (metadata == null || isExpired(metadata)) {
            if (metadata != null) deleteFileAndMeta(metadata);
            ctx.status(404).result("File not found or has expired.");
            return;
        }

        Path filePath = Path.of(MainApp.UPLOAD_DIR, metadata.id);
        if (!Files.exists(filePath)) {
            ctx.status(404).result("File not found on server.");
            return;
        }

        ctx.header("Content-Disposition", "attachment; filename=\"" + metadata.originalFilename + "\"");
        try (InputStream fileStream = new FileInputStream(filePath.toFile())) {
            ctx.result(fileStream);
        }

        deleteFileAndMeta(metadata);
    }

    public static void cleanupExpiredFiles() {
        System.out.println("Running hourly cleanup task...");
        MainApp.fileStore.values().stream()
            .filter(FileHandler::isExpired)
            .forEach(FileHandler::deleteFileAndMeta);
    }

    private static boolean isExpired(FileMetadata metadata) {
        return Instant.now().isAfter(metadata.expiresAt) || metadata.downloadLimit <= 0;
    }

    private static void deleteFileAndMeta(FileMetadata metadata) {
        System.out.println("Deleting file: " + metadata.originalFilename);
        try {
            Files.deleteIfExists(Path.of(MainApp.UPLOAD_DIR, metadata.id));
            MainApp.fileStore.remove(metadata.id);
        } catch (Exception e) {
            System.err.println("Error deleting file " + metadata.id + ": " + e.getMessage());
        }
    }
}