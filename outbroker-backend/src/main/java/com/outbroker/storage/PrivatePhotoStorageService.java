package com.outbroker.storage;

/**
 * Private binary object storage for property verification photographs.
 * Zero public URLs are exposed; all reads stream exclusively through authenticated endpoints.
 */
public interface PrivatePhotoStorageService {

    void storePrivateJpeg(String storageKey, byte[] jpegBytes);

    byte[] loadPrivateJpeg(String storageKey);

    default void storePrivateObject(String storageKey, byte[] bytes, String contentType) {
        storePrivateJpeg(storageKey, bytes);
    }

    default byte[] loadPrivateObject(String storageKey) {
        return loadPrivateJpeg(storageKey);
    }

    void deletePrivateObject(String storageKey);

    String storageBackendName();
}
