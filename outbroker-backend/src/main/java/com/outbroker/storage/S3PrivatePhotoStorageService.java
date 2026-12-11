package com.outbroker.storage;

import com.outbroker.common.ApiExceptions;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

/**
 * Private AWS S3 / Cloudflare R2 verification photo storage.
 * Objects are uploaded privately without public ACLs and served only via authenticated streaming.
 */
public class S3PrivatePhotoStorageService implements PrivatePhotoStorageService {

    private final S3Client s3Client;
    private final String bucket;

    public S3PrivatePhotoStorageService(S3Client s3Client, String bucket) {
        this.s3Client = s3Client;
        this.bucket = bucket;
    }

    @Override
    public void storePrivateJpeg(String storageKey, byte[] jpegBytes) {
        storePrivateObject(storageKey, jpegBytes, "image/jpeg");
    }

    @Override
    public void storePrivateObject(String storageKey, byte[] bytes, String contentType) {
        String resolvedContentType = (contentType == null || contentType.isBlank())
                ? "application/octet-stream"
                : contentType;
        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucket)
                .key(storageKey)
                .contentType(resolvedContentType)
                .cacheControl("no-store")
                .build();
        s3Client.putObject(request, RequestBody.fromBytes(bytes));
    }

    @Override
    public byte[] loadPrivateJpeg(String storageKey) {
        try {
            GetObjectRequest request = GetObjectRequest.builder()
                    .bucket(bucket)
                    .key(storageKey)
                    .build();
            ResponseBytes<GetObjectResponse> response = s3Client.getObjectAsBytes(request);
            return response.asByteArray();
        } catch (NoSuchKeyException e) {
            throw new ApiExceptions.ResourceNotFoundException("Private verification photo not found in storage.");
        }
    }

    @Override
    public void deletePrivateObject(String storageKey) {
        DeleteObjectRequest request = DeleteObjectRequest.builder()
                .bucket(bucket)
                .key(storageKey)
                .build();
        s3Client.deleteObject(request);
    }

    @Override
    public String storageBackendName() {
        return "S3_R2_PRIVATE";
    }
}
