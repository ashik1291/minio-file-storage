package com.example.filestorage.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "file_metadata")
public class FileMetadata {

    @Id
    private UUID id;
    private String objectKey;
    private String originalFilename;
    private String contentType;
    private long size;
    private Instant uploadedAt;

    protected FileMetadata() { }

    public FileMetadata(UUID id, String objectKey, String originalFilename,
                        String contentType, long size, Instant uploadedAt) {
        this.id = id;
        this.objectKey = objectKey;
        this.originalFilename = originalFilename;
        this.contentType = contentType;
        this.size = size;
        this.uploadedAt = uploadedAt;
    }

    public UUID getId() { return id; }
    public String getObjectKey() { return objectKey; }
    public String getOriginalFilename() { return originalFilename; }
    public String getContentType() { return contentType; }
    public long getSize() { return size; }
    public Instant getUploadedAt() { return uploadedAt; }
}
