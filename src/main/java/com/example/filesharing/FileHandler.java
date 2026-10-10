package com.example.filesharing;

import io.javalin.http.Context;
import io.javalin.http.UploadedFile;
import java.io.InputStream;
import java.util.Optional;

/** HTTP handlers. Business rules live in {@link FileStore}; this class only speaks HTTP. */
public class FileHandler {

    private final FileStore store;

    public FileHandler(FileStore store) {
        this.store = store;
    }

    public void upload(Context ctx) throws Exception {
        UploadedFile file = ctx.uploadedFile("file");
        if (file == null) {
            ctx.status(400).result("No file uploaded. Send multipart/form-data with a 'file' field.");
            return;
        }

        FileMetadata meta;
        try (InputStream in = file.content()) {
            meta = store.save(file.filename(), in);
        }

        String url = ctx.scheme() + "://" + ctx.host() + "/view/" + meta.id();
        ctx.status(201)
                .contentType("application/json")
                .result("{\"url\":\"" + url + "\",\"expiresAt\":\"" + meta.expiresAt() + "\"}");
    }

    /** Confirmation page, so link-preview bots in chat apps don't burn the one-time download. */
    public void view(Context ctx) {
        Optional<FileMetadata> meta = store.peek(ctx.pathParam("id"));
        if (meta.isEmpty()) {
            ctx.status(404).result("File not found or has expired.");
            return;
        }

        String name = escapeHtml(meta.get().originalFilename());
        ctx.html("""
                <!doctype html>
                <html><body style="font-family:sans-serif;max-width:32rem;margin:4rem auto">
                <h1>Download file</h1>
                <p>File: <b>%s</b></p>
                <p>This file is deleted as soon as you download it.</p>
                <a href="/download/%s"><button>Download now</button></a>
                </body></html>
                """.formatted(name, meta.get().id()));
    }

    public void download(Context ctx) throws Exception {
        Optional<FileStore.Claimed> claimed = store.claim(ctx.pathParam("id"));
        if (claimed.isEmpty()) {
            ctx.status(404).result("File not found or has expired.");
            return;
        }

        String name = safeHeaderFilename(claimed.get().meta().originalFilename());
        ctx.header("Content-Disposition", "attachment; filename=\"" + name + "\"")
                .contentType("application/octet-stream")
                .result(claimed.get().bytes());
    }

    static String escapeHtml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    /** Strips characters that could break out of the Content-Disposition header. */
    static String safeHeaderFilename(String s) {
        String cleaned = s.replaceAll("[\\r\\n\"\\\\]", "_");
        return cleaned.isBlank() ? "download" : cleaned;
    }
}
