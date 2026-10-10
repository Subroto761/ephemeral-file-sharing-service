# Ephemeral File Sharing Service

[![CI](https://github.com/Subroto761/ephemeral-file-sharing-service/actions/workflows/ci.yml/badge.svg)](https://github.com/Subroto761/ephemeral-file-sharing-service/actions/workflows/ci.yml)

A small, containerised Java microservice for sharing a file **once**. You upload a file, get a link, and the file is deleted from the server the moment someone downloads it. If nobody downloads it, it expires after 24 hours.

**Stack:** Java 17 · Javalin · Maven · Docker (multi-stage, non-root) · GitHub Actions

## How it works

```
 Client                         Service                          Disk
   │  POST /upload (multipart)    │                                │
   │ ───────────────────────────▶ │  save bytes as <uuid> ───────▶ │
   │ ◀─── 201 {"url": ".../view/<uuid>"}                           │
   │                              │                                │
   │  GET /view/<uuid>            │  peek (does NOT consume)       │
   │ ◀─── confirmation page ───── │                                │
   │                              │                                │
   │  GET /download/<uuid>        │  claim: remove from map  ────▶ │ read, then delete
   │ ◀─── file bytes ──────────── │                                │
   │                              │                                │
   │  GET /download/<uuid> again  │                                │
   │ ◀─── 404 ─────────────────── │                                │
```

A few design choices worth noting:

- **One-time download is race-safe.** `FileStore.claim()` removes the entry from a `ConcurrentHashMap` atomically, so if two requests arrive together only one can win.
- **There is a confirmation page before the download.** Chat apps like Slack and WhatsApp fetch links to build previews. Without this page, the preview bot would use up the single download.
- **Expired files are cleaned up two ways.** They are removed lazily when someone requests them, and a scheduled job purges them every hour, so abandoned uploads don't fill the disk.
- **Untrusted input is escaped.** Filenames are HTML-escaped on the view page and sanitised in the `Content-Disposition` header.
- **The container is hardened.** It uses a multi-stage build (the JDK stays out of the runtime image), runs as a non-root user, and is configured entirely through environment variables.

## API

| Method | Path | Description |
|---|---|---|
| `POST` | `/upload` | Multipart form with a `file` field. Returns `201` and `{"url": "...", "expiresAt": "..."}` |
| `GET` | `/view/{id}` | Confirmation page (does not consume the file) |
| `GET` | `/download/{id}` | Returns the file and deletes it. Any later request gets `404` |
| `GET` | `/health` | Liveness check, returns `ok` |

## Run it

**With Docker Compose**

```bash
docker compose up --build
```

**Without Docker** (needs Java 17 and Maven)

```bash
mvn package
java -jar target/filesharing.jar
```

**Try it**

```bash
curl -F "file=@notes.txt" http://localhost:7070/upload
# {"url":"http://localhost:7070/view/3f2c...","expiresAt":"..."}
```

## Configuration

| Variable | Default | Meaning |
|---|---|---|
| `PORT` | `7070` | HTTP port |
| `UPLOAD_DIR` | `uploads` (`/app/uploads` in Docker) | Where files are stored |
| `FILE_TTL_HOURS` | `24` | Hours before an undownloaded file expires |
| `MAX_UPLOAD_MB` | `100` | Maximum upload size |

## Tests

```bash
mvn test
```

The tests start the real HTTP server on a random port and check four things: a file downloads exactly once, the view page doesn't consume it, malicious filenames are escaped, and expired files are purged (using a controllable clock). CI also builds the Docker image and runs an end-to-end smoke test against the container.

## Limitations and next steps

- Metadata is kept in memory, so a restart forgets existing links. Moving it to **Redis** with key TTLs would fix this and allow more than one replica.
- Files are stored on local disk. **S3 or Azure Blob Storage** with lifecycle rules would scale better.
- There is no authentication or rate limiting yet.

## Author

**Subroto Mondal** · [GitHub](https://github.com/Subroto761) · [LinkedIn](https://www.linkedin.com/in/cnctsubroto)
