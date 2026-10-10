package com.example.filesharing;

import java.time.Instant;

/** What the service remembers about an uploaded file. The bytes live on disk under {@code id}. */
public record FileMetadata(String id, String originalFilename, Instant expiresAt) {

    public boolean isExpired(Instant now) {
        return now.isAfter(expiresAt);
    }
}
