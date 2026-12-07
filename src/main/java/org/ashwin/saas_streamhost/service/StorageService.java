package org.ashwin.saas_streamhost.service;

import java.io.InputStream;
import java.time.Duration;

/**
 * Storage abstraction supporting S3 and local filesystem backends.
 */
public interface StorageService {

    String upload(String key, InputStream inputStream, String contentType, long size);

    byte[] download(String key);

    void delete(String key);

    String getPresignedUrl(String key, Duration expiry);

    void deleteByPrefix(String prefix);
}
