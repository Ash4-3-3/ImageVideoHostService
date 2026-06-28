package org.ashwin.saas_streamhost.service;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.dto.ImageTransformParams;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class TransformCacheService {

    private final S3StorageService storageService;

    public Optional<byte[]> getCached(Long userId, Long imageId, ImageTransformParams params) {
        String key = buildCacheKey(userId, imageId, params);
        try {
            byte[] data = storageService.download(key);
            return Optional.of(data);
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    public void putCache(Long userId, Long imageId, ImageTransformParams params,
                         byte[] data, String contentType) {
        String key = buildCacheKey(userId, imageId, params);
        try {
            storageService.upload(key, new ByteArrayInputStream(data), contentType, data.length);
        } catch (Exception ignored) {
        }
    }

    public void invalidate(Long userId, Long imageId) {
        String prefix = "cache/" + userId + "/images/" + imageId + "/";
        try {
            storageService.deleteByPrefix(prefix);
        } catch (Exception ignored) {
        }
    }

    public String buildCacheKey(Long userId, Long imageId, ImageTransformParams params) {
        String format = params.getFormat() != null ? params.getFormat() : "orig";
        return "cache/" + userId + "/images/" + imageId + "/" + params.toCacheKey() + "." + format;
    }
}
