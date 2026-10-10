package com.example.filesharing;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Keeps file metadata in memory and file bytes on disk.
 *
 * The one-time-download guarantee comes from {@link #claim(String)}: it removes the
 * entry from the map atomically, so if two people open the link at the same moment
 * only one of them gets the file.
 */
public class FileStore {

    private static final Logger log = LoggerFactory.getLogger(FileStore.class);

    private final Map<String, FileMetadata> files = new ConcurrentHashMap<>();
    private final Path dir;
    private final Duration ttl;
    private final Clock clock;

    public FileStore(Path dir, Duration ttl) {
        this(dir, ttl, Clock.systemUTC());
    }

    FileStore(Path dir, Duration ttl, Clock clock) {
        this.dir = dir;
        this.ttl = ttl;
        this.clock = clock;
    }

    public FileMetadata save(String originalFilename, InputStream content) throws IOException {
        String id = UUID.randomUUID().toString();
        Files.copy(content, dir.resolve(id));
        FileMetadata meta = new FileMetadata(id, originalFilename, clock.instant().plus(ttl));
        files.put(id, meta);
        log.info("Stored file {} (expires {})", id, meta.expiresAt());
        return meta;
    }

    /** Looks at a file without consuming it. Expired files are cleaned up and reported as missing. */
    public Optional<FileMetadata> peek(String id) {
        FileMetadata meta = files.get(id);
        if (meta != null && meta.isExpired(clock.instant())) {
            delete(meta);
            return Optional.empty();
        }
        return Optional.ofNullable(meta);
    }

    /**
     * Takes a file out of the store and returns its bytes. After this call the file is gone
     * from memory and disk, so a second request for the same id returns empty.
     */
    public Optional<Claimed> claim(String id) throws IOException {
        FileMetadata meta = files.remove(id);
        if (meta == null) {
            return Optional.empty();
        }
        Path path = dir.resolve(meta.id());
        try {
            if (meta.isExpired(clock.instant()) || !Files.exists(path)) {
                return Optional.empty();
            }
            return Optional.of(new Claimed(meta, Files.readAllBytes(path)));
        } finally {
            Files.deleteIfExists(path);
        }
    }

    public void purgeExpired() {
        files.values().stream()
                .filter(meta -> meta.isExpired(clock.instant()))
                .forEach(this::delete);
    }

    int size() {
        return files.size();
    }

    private void delete(FileMetadata meta) {
        files.remove(meta.id());
        try {
            Files.deleteIfExists(dir.resolve(meta.id()));
            log.info("Deleted expired file {}", meta.id());
        } catch (IOException e) {
            log.warn("Could not delete {}: {}", meta.id(), e.getMessage());
        }
    }

    public record Claimed(FileMetadata meta, byte[] bytes) {}
}
