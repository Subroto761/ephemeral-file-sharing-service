package com.example.filesharing;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FileStoreTest {

    @TempDir Path dir;

    /** A clock the test can move forward. */
    static class MutableClock extends Clock {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        @Override public Instant instant() { return now; }
        @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
    }

    @Test
    void expiredFilesArePurgedFromMemoryAndDisk() throws Exception {
        MutableClock clock = new MutableClock();
        FileStore store = new FileStore(dir, Duration.ofHours(24), clock);
        FileMetadata meta = store.save("a.txt", new ByteArrayInputStream("x".getBytes()));

        clock.now = clock.now.plus(Duration.ofHours(23));
        store.purgeExpired();
        assertEquals(1, store.size(), "not expired yet");

        clock.now = clock.now.plus(Duration.ofHours(2));
        store.purgeExpired();
        assertEquals(0, store.size());
        assertFalse(Files.exists(dir.resolve(meta.id())));
    }

    @Test
    void expiredFileCannotBeClaimed() throws Exception {
        MutableClock clock = new MutableClock();
        FileStore store = new FileStore(dir, Duration.ofHours(1), clock);
        FileMetadata meta = store.save("a.txt", new ByteArrayInputStream("x".getBytes()));

        clock.now = clock.now.plus(Duration.ofHours(2));
        assertTrue(store.claim(meta.id()).isEmpty());
        assertFalse(Files.exists(dir.resolve(meta.id())));
    }
}
