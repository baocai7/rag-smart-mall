package com.example.smartmall.file;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.smartmall.file.infrastructure.storage.MinioObjectStorage;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

/** Exercises the storage adapter against a real MinIO process and its stop/recovery boundary. */
class MinioObjectStorageOutageIT {

    private static final String ACCESS_KEY = "synthetic-access";
    private static final String SECRET_KEY = "synthetic-secret-key";
    private static final String BUCKET = "integration-test";

    @TempDir
    Path tempDir;

    @Test
    void unavailableProcessMapsToDependencyErrorAndAdapterWorksAfterRecovery() throws Exception {
        try (GenericContainer<?> minio = new GenericContainer<>("minio/minio:RELEASE.2025-09-07T16-13-09Z")
                .withEnv("MINIO_ROOT_USER", ACCESS_KEY)
                .withEnv("MINIO_ROOT_PASSWORD", SECRET_KEY)
                .withCommand("server", "/data")
                .withExposedPorts(9000)
                .waitingFor(Wait.forHttp("/minio/health/live").forStatusCode(200)
                        .withStartupTimeout(Duration.ofMinutes(2)))) {
            minio.start();
            MinioClient client = client(minio);
            MinioClient initialClient = client;
            client.makeBucket(MakeBucketArgs.builder().bucket(BUCKET).build());
            MinioObjectStorage storage = new MinioObjectStorage(client);
            Path object = tempDir.resolve("synthetic.txt");
            Files.writeString(object, "synthetic payload");

            storage.put(BUCKET, "probe.txt", object, "text/plain");
            try (var input = storage.get(BUCKET, "probe.txt")) {
                assertThat(new String(input.readAllBytes())).isEqualTo("synthetic payload");
            }

            minio.stop();
            assertThatThrownBy(() -> storage.get(BUCKET, "probe.txt"))
                    .isInstanceOf(ApiException.class)
                    .satisfies(error -> assertThat(((ApiException) error).errorCode())
                            .isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE))
                    .hasMessage("File storage is temporarily unavailable.");
            assertThatThrownBy(() -> initialClient.bucketExists(BucketExistsArgs.builder().bucket(BUCKET).build()))
                    .isInstanceOf(Exception.class);

            minio.start();
            // Testcontainers creates a replacement container on start, so reconnect to its mapped port.
            client = client(minio);
            MinioClient recoveredClient = client;
            assertThat(recoveredClient.bucketExists(BucketExistsArgs.builder().bucket(BUCKET).build())).isFalse();
            recoveredClient.makeBucket(MakeBucketArgs.builder().bucket(BUCKET).build());
            MinioObjectStorage recoveredStorage = new MinioObjectStorage(recoveredClient);
            recoveredStorage.put(BUCKET, "recovered.txt", object, "text/plain");
            try (var input = recoveredStorage.get(BUCKET, "recovered.txt")) {
                assertThat(new String(input.readAllBytes())).isEqualTo("synthetic payload");
            }
        }
    }

    private MinioClient client(GenericContainer<?> minio) {
        return MinioClient.builder()
                .endpoint("http://" + minio.getHost() + ":" + minio.getMappedPort(9000))
                .credentials(ACCESS_KEY, SECRET_KEY)
                .build();
    }
}
