package com.example.filesharing;

import static org.junit.jupiter.api.Assertions.*;

import io.javalin.Javalin;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FileSharingApiTest {

    @TempDir Path uploadDir;

    private Javalin app;
    private String base;
    private final HttpClient http = HttpClient.newHttpClient();

    @BeforeEach
    void start() {
        app = MainApp.createApp(new FileStore(uploadDir, Duration.ofHours(1)), 10_000_000).start(0);
        base = "http://localhost:" + app.port();
    }

    @AfterEach
    void stop() {
        app.stop();
    }

    @Test
    void fileCanBeDownloadedExactlyOnce() throws Exception {
        String id = upload("notes.txt", "hello world");

        HttpResponse<String> view = get("/view/" + id);
        assertEquals(200, view.statusCode());
        assertTrue(view.body().contains("notes.txt"));

        HttpResponse<String> first = get("/download/" + id);
        assertEquals(200, first.statusCode());
        assertEquals("hello world", first.body());
        assertTrue(first.headers().firstValue("Content-Disposition").orElse("").contains("notes.txt"));

        assertEquals(404, get("/download/" + id).statusCode(), "second download must fail");
        assertEquals(0, Files.list(uploadDir).count(), "file must be removed from disk");
    }

    @Test
    void viewPageDoesNotConsumeTheFile() throws Exception {
        String id = upload("a.txt", "abc");
        get("/view/" + id);
        get("/view/" + id);
        assertEquals("abc", get("/download/" + id).body());
    }

    @Test
    void filenameIsHtmlEscapedOnViewPage() throws Exception {
        String id = upload("<script>alert(1)</script>.txt", "x");
        String body = get("/view/" + id).body();
        assertFalse(body.contains("<script>"));
        assertTrue(body.contains("&lt;script&gt;"));
    }

    @Test
    void uploadWithoutFileIsRejected() throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(base + "/upload"))
                .POST(HttpRequest.BodyPublishers.noBody()).build();
        assertEquals(400, http.send(req, HttpResponse.BodyHandlers.ofString()).statusCode());
    }

    @Test
    void unknownIdReturns404() throws Exception {
        assertEquals(404, get("/view/does-not-exist").statusCode());
        assertEquals(404, get("/download/does-not-exist").statusCode());
    }

    private String upload(String filename, String content) throws Exception {
        String boundary = "----test-boundary";
        String body = "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\"" + filename + "\"\r\n"
                + "Content-Type: text/plain\r\n\r\n"
                + content + "\r\n"
                + "--" + boundary + "--\r\n";
        HttpRequest req = HttpRequest.newBuilder(URI.create(base + "/upload"))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
        assertEquals(201, res.statusCode(), res.body());
        assertTrue(res.headers().firstValue("Content-Type").orElse("").startsWith("application/json"));

        Matcher m = Pattern.compile("/view/([0-9a-f-]{36})").matcher(res.body());
        assertTrue(m.find(), "response should contain a view URL: " + res.body());
        return m.group(1);
    }

    private HttpResponse<String> get(String path) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create(base + path)).build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
