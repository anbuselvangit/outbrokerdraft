package com.outbroker.storage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;

import java.net.URI;
import java.nio.file.Path;

/**
 * Configures private verification photo storage.
 *
 * Production safety rule:
 *  - When the active Spring profile includes `prod`, S3/R2 bucket, region, access key, and secret key
 *    are MANDATORY. Startup fails fast with IllegalStateException if any key is missing.
 *  - Local filesystem fallback is strictly forbidden in `prod` and enabled only in non-prod profiles.
 */
@Configuration
public class PrivatePhotoStorageConfig {

    private static final Logger log = LoggerFactory.getLogger(PrivatePhotoStorageConfig.class);

    @Bean
    public PrivatePhotoStorageService privatePhotoStorageService(
            Environment environment,
            @Value("${outbroker.storage.s3-bucket:}") String s3Bucket,
            @Value("${outbroker.storage.s3-region:}") String s3Region,
            @Value("${outbroker.storage.s3-endpoint:}") String s3Endpoint,
            @Value("${outbroker.storage.s3-access-key:}") String s3AccessKey,
            @Value("${outbroker.storage.s3-secret-key:}") String s3SecretKey,
            @Value("${outbroker.storage.s3-path-style:true}") boolean s3PathStyle,
            @Value("${outbroker.storage.local-private-dir:./.outbroker-private-storage}") String localPrivateDir
    ) {
        boolean isProd = environment.acceptsProfiles(Profiles.of("prod"));
        return buildStorageService(
                isProd, s3Bucket, s3Region, s3Endpoint, s3AccessKey, s3SecretKey, s3PathStyle, localPrivateDir
        );
    }

    public static PrivatePhotoStorageService buildStorageService(
            boolean isProd,
            String s3Bucket,
            String s3Region,
            String s3Endpoint,
            String s3AccessKey,
            String s3SecretKey,
            boolean s3PathStyle,
            String localPrivateDir
    ) {
        boolean hasBucket = s3Bucket != null && !s3Bucket.isBlank();
        boolean hasRegion = s3Region != null && !s3Region.isBlank();
        boolean hasAccessKey = s3AccessKey != null && !s3AccessKey.isBlank();
        boolean hasSecretKey = s3SecretKey != null && !s3SecretKey.isBlank();
        boolean s3FullyConfigured = hasBucket && hasRegion && hasAccessKey && hasSecretKey;

        if (isProd) {
            if (!s3FullyConfigured) {
                throw new IllegalStateException(
                        "FATAL STARTUP ERROR: Production profile requires OUTBROKER_S3_BUCKET, OUTBROKER_S3_REGION, "
                                + "OUTBROKER_S3_ACCESS_KEY, and OUTBROKER_S3_SECRET_KEY. "
                                + "Local private storage fallback is strictly disabled in production."
                );
            }
            S3Client client = createS3Client(s3Region.trim(), s3Endpoint, s3AccessKey.trim(), s3SecretKey.trim(), s3PathStyle);
            log.info("Initialized private S3/R2 verification photo storage for production bucket '{}'.", s3Bucket.trim());
            return new S3PrivatePhotoStorageService(client, s3Bucket.trim());
        }

        if (s3FullyConfigured) {
            S3Client client = createS3Client(s3Region.trim(), s3Endpoint, s3AccessKey.trim(), s3SecretKey.trim(), s3PathStyle);
            log.info("Initialized private S3/R2 verification photo storage for non-prod bucket '{}'.", s3Bucket.trim());
            return new S3PrivatePhotoStorageService(client, s3Bucket.trim());
        }

        Path resolvedDir = Path.of(localPrivateDir != null && !localPrivateDir.isBlank()
                ? localPrivateDir.trim()
                : "./.outbroker-private-storage");
        log.warn("Non-prod profile without S3/R2 keys: using local private verification storage at '{}'.", resolvedDir.toAbsolutePath().normalize());
        return new LocalPrivatePhotoStorageService(resolvedDir);
    }

    private static S3Client createS3Client(
            String region,
            String endpoint,
            String accessKey,
            String secretKey,
            boolean pathStyle
    ) {
        S3ClientBuilder builder = S3Client.builder()
                .region(Region.of(region))
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey)))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(pathStyle).build());
        if (endpoint != null && !endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint.trim()));
        }
        return builder.build();
    }
}
