package com.gurukul.notes;

import com.gurukul.util.CorrelationUtils;
import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.Optional;

@Slf4j
@Component
class MinioStorageClient {

    private final boolean enabled;
    private final String bucket;
    private final MinioClient minioClient;
    private final CircuitBreakerFactory<?, ?> circuitBreakerFactory;

    @Autowired
    MinioStorageClient(
            @Value("${app.minio.enabled:false}") boolean enabled,
            @Value("${app.minio.endpoint:http://localhost:9000}") String endpoint,
            @Value("${app.minio.access-key:minioadmin}") String accessKey,
            @Value("${app.minio.secret-key:minioadmin123}") String secretKey,
            @Value("${app.minio.bucket:gurukul-materials}") String bucket,
            @Autowired(required = false) CircuitBreakerFactory<?, ?> circuitBreakerFactory) {
        this.enabled = enabled;
        this.bucket = bucket;
        this.circuitBreakerFactory = circuitBreakerFactory;
        this.minioClient = enabled
                ? MinioClient.builder().endpoint(endpoint).credentials(accessKey, secretKey).build()
                : null;
    }

    boolean isEnabled() {
        return enabled && minioClient != null;
    }

    Optional<String> uploadObject(String objectKey, InputStream stream, long size, String contentType) {
        if (!isEnabled()) return Optional.empty();
        return runWithBreaker(() -> {
            ensureBucket();
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectKey)
                    .stream(stream, size, -1)
                    .contentType(contentType)
                    .build());
            return Optional.of("minio://" + bucket + "/" + objectKey);
        }, "uploadObject");
    }

    Optional<Resource> loadObject(String objectKey) {
        if (!isEnabled()) return Optional.empty();
        return runWithBreaker(() -> {
            InputStream stream = minioClient.getObject(GetObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectKey)
                    .build());
            return Optional.<Resource>of(new InputStreamResource(stream));
        }, "loadObject");
    }

    void deleteObject(String objectKey) {
        if (!isEnabled()) return;
        runWithBreaker(() -> {
            minioClient.removeObject(RemoveObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectKey)
                    .build());
            return Optional.empty();
        }, "deleteObject");
    }

    private void ensureBucket() throws Exception {
        boolean exists = minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
        if (!exists) {
            minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
        }
    }

    private <T> Optional<T> runWithBreaker(ThrowingSupplier<Optional<T>> call, String op) {
        String corrId = CorrelationUtils.currentOrNone();
        if (circuitBreakerFactory == null) {
            try {
                return call.get();
            } catch (Exception ex) {
                log.warn("[corrId={}] MINIO_UNAVAILABLE op={} reason={}", corrId, op, ex.getMessage());
                return Optional.empty();
            }
        }
        return circuitBreakerFactory.create("minio").run(
                () -> {
                    try {
                        return call.get();
                    } catch (Exception ex) {
                        throw new RuntimeException(ex);
                    }
                },
                throwable -> {
                    log.warn("[corrId={}] MINIO_CIRCUIT_FALLBACK op={} reason={}", corrId, op, throwable.getMessage());
                    return Optional.empty();
                }
        );
    }

    @FunctionalInterface
    private interface ThrowingSupplier<T> {
        T get() throws Exception;
    }
}
