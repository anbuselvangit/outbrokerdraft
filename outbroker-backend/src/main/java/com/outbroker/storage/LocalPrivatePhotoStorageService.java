package com.outbroker.storage;

import com.outbroker.common.ApiExceptions;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * Non-production private filesystem fallback for dev, postgres-local, and automated integration tests.
 * Strictly disabled in production profile by PrivatePhotoStorageConfig.
 */
public class LocalPrivatePhotoStorageService implements PrivatePhotoStorageService {

    private final Path baseDirectory;

    public LocalPrivatePhotoStorageService(Path baseDirectory) {
        this.baseDirectory = baseDirectory.toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.baseDirectory);
        } catch (IOException e) {
            throw new IllegalStateException("Unable to initialize private photo storage directory.", e);
        }
    }

    @Override
    public void storePrivateJpeg(String storageKey, byte[] jpegBytes) {
        Path target = resolveSafePath(storageKey);
        try {
            Path parent = target.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.write(target, jpegBytes, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to persist private verification photo.", e);
        }
    }

    @Override
    public byte[] loadPrivateJpeg(String storageKey) {
        Path target = resolveSafePath(storageKey);
        if (!Files.exists(target) || !Files.isRegularFile(target)) {
            throw new ApiExceptions.ResourceNotFoundException("Private verification photo not found.");
        }
        try {
            return Files.readAllBytes(target);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read private verification photo.", e);
        }
    }

    @Override
    public void deletePrivateObject(String storageKey) {
        Path target = resolveSafePath(storageKey);
        try {
            Files.deleteIfExists(target);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to delete private verification photo.", e);
        }
    }

    @Override
    public String storageBackendName() {
        return "LOCAL_PRIVATE_NON_PROD";
    }

    private Path resolveSafePath(String storageKey) {
        if (storageKey == null || storageKey.isBlank() || storageKey.contains("..") || storageKey.startsWith("/")) {
            throw new ApiExceptions.BadRequestException("Invalid storage key.");
        }
        Path resolved = baseDirectory.resolve(storageKey).toAbsolutePath().normalize();
        if (!resolved.startsWith(baseDirectory)) {
            throw new ApiExceptions.ForbiddenOperationException("Storage key escapes private storage boundary.");
        }
        return resolved;
    }
}
