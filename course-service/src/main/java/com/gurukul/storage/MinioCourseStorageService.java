package com.gurukul.storage;

import com.gurukul.security.CorrelationIdFilter;
import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.http.Method;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class MinioCourseStorageService {

    private final boolean enabled;
    private final String bucket;
    private final MinioClient minioClient;
    private final CircuitBreakerFactory<?, ?> circuitBreakerFactory;

    @Autowired
    public MinioCourseStorageService(
            @Value("${app.minio.enabled:false}") boolean enabled,
            @Value("${app.minio.endpoint:http://localhost:9000}") String endpoint,
            @Value("${app.minio.access-key:minioadmin}") String accessKey,
            @Value("${app.minio.secret-key:minioadmin123}") String secretKey,
            @Value("${app.minio.bucket:gurukul-courses}") String bucket,
            @Autowired(required = false) CircuitBreakerFactory<?, ?> circuitBreakerFactory) {
        this.enabled = enabled;
        this.bucket = bucket;
        this.circuitBreakerFactory = circuitBreakerFactory;
        this.minioClient = enabled
                ? MinioClient.builder().endpoint(endpoint).credentials(accessKey, secretKey).build()
                : null;
    }

    public boolean isEnabled() {
        return enabled && minioClient != null;
    }

    public Optional<String> uploadObject(String objectKey, InputStream stream, long size, String contentType) {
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

    public Optional<Resource> loadObject(String objectKey) {
        if (!isEnabled()) return Optional.empty();
        return runWithBreaker(() -> {
            InputStream stream = minioClient.getObject(GetObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectKey)
                    .build());
            return Optional.<Resource>of(new InputStreamResource(stream));
        }, "loadObject");
    }

    public Optional<String> getPresignedDownloadUrl(String objectKey, int expiryMinutes) {
        if (!isEnabled()) return Optional.empty();
        return runWithBreaker(() -> {
            ensureBucket();
            String url = minioClient.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .method(Method.GET)
                    .bucket(bucket)
                    .object(objectKey)
                    .expiry(expiryMinutes, TimeUnit.MINUTES)
                    .build());
            return Optional.of(url);
        }, "presignUrl");
    }

    private void ensureBucket() throws Exception {
        if (!minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
            minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
        }
    }

    private <T> Optional<T> runWithBreaker(ThrowingSupplier<Optional<T>> call, String op) {
        String corrId = MDC.get(CorrelationIdFilter.MDC_KEY);
        if (circuitBreakerFactory == null) {
            try {
                return call.get();
            } catch (Exception ex) {
                log.warn("[corrId={}] COURSE_MINIO_UNAVAILABLE op={} reason={}",
                        corrId != null ? corrId : "none", op, ex.getMessage());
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
                    log.warn("[corrId={}] COURSE_MINIO_FALLBACK op={} reason={}",
                            corrId != null ? corrId : "none", op, throwable.getMessage());
                    return Optional.empty();
                }
        );
    }

    @FunctionalInterface
    private interface ThrowingSupplier<T> {
        T get() throws Exception;
    }
}
