package com.example.filestorage.repository;

import com.example.filestorage.config.MinioConfig;
import io.minio.GetObjectArgs;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.MinioClient;
import org.springframework.stereotype.Repository;

import java.io.InputStream;

/**
 * Repository wrapper around the MinIO client. Hides all SDK-specific
 * argument builders from callers so the rest of the application talks
 * to a small, intention-revealing interface.
 */
@Repository
public class MinioStorageRepository {

    private final MinioClient client;
    private final String bucket;

    public MinioStorageRepository(MinioClient client, MinioConfig config) {
        this.client = client;
        this.bucket = config.getBucket();
    }

    public void upload(String objectKey, InputStream data, long size, String contentType) throws Exception {
        client.putObject(PutObjectArgs.builder()
                .bucket(bucket)
                .object(objectKey)
                .stream(data, size, -1)
                .contentType(contentType)
                .build());
    }

    public InputStream download(String objectKey) throws Exception {
        return client.getObject(GetObjectArgs.builder()
                .bucket(bucket)
                .object(objectKey)
                .build());
    }

    public void delete(String objectKey) throws Exception {
        client.removeObject(RemoveObjectArgs.builder()
                .bucket(bucket)
                .object(objectKey)
                .build());
    }
}
