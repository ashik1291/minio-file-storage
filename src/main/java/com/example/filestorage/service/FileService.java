package com.example.filestorage.service;

import com.example.filestorage.exception.FileNotFoundException;
import com.example.filestorage.model.FileMetadata;
import com.example.filestorage.repository.FileMetadataRepository;
import com.example.filestorage.repository.MinioStorageRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class FileService {

    private final FileMetadataRepository metadataRepo;
    private final MinioStorageRepository storage;

    public FileService(FileMetadataRepository metadataRepo, MinioStorageRepository storage) {
        this.metadataRepo = metadataRepo;
        this.storage = storage;
    }

    @Transactional
    public FileMetadata store(MultipartFile file) throws Exception {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("File must not be empty");
        }
        UUID id = UUID.randomUUID();
        String objectKey = id.toString();
        String contentType = file.getContentType() != null ? file.getContentType() : "application/octet-stream";

        try (InputStream in = file.getInputStream()) {
            storage.upload(objectKey, in, file.getSize(), contentType);
        }

        FileMetadata metadata = new FileMetadata(
                id, objectKey, file.getOriginalFilename(),
                contentType, file.getSize(), Instant.now()
        );
        return metadataRepo.save(metadata);
    }

    public InputStream load(UUID id) throws Exception {
        FileMetadata metadata = getMetadata(id);
        return storage.download(metadata.getObjectKey());
    }

    public FileMetadata getMetadata(UUID id) {
        return metadataRepo.findById(id)
                .orElseThrow(() -> new FileNotFoundException(id));
    }

    public List<FileMetadata> list() {
        return metadataRepo.findAll();
    }

    @Transactional
    public void delete(UUID id) throws Exception {
        FileMetadata metadata = getMetadata(id);
        storage.delete(metadata.getObjectKey());
        metadataRepo.delete(metadata);
    }
}
