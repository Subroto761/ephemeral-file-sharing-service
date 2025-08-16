package com.example.filesharing;

import java.time.Instant;

public class FileMetadata {
    final String id;
    final String originalFilename;
    final Instant expiresAt;
    int downloadLimit;

    public FileMetadata(String id, String originalFilename, Instant expiresAt, int downloadLimit) {
        this.id = id;
        this.originalFilename = originalFilename;
        this.expiresAt = expiresAt;
        this.downloadLimit = downloadLimit;
    }
}