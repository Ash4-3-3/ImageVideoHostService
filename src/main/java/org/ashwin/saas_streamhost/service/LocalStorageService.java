package org.ashwin.saas_streamhost.service;

import org.ashwin.saas_streamhost.exception.StorageException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

/**
 * Local filesystem storage backend for development and testing.
 */
@Service
@ConditionalOnProperty(name = "storage.type", havingValue = "local", matchIfMissing = true)
public class LocalStorageService implements StorageService {

    private final Path rootDir;
    private final String baseUrl;
    private final byte[] signingSecret;

    public LocalStorageService(
            @Value("${storage.local-dir:./storage}") String localDir,
            @Value("${app.base-url:http://localhost:8080}") String baseUrl,
            @Value("${jwt.secret}") String jwtSecret) {
        this.rootDir = Path.of(localDir).toAbsolutePath().normalize();
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.signingSecret = jwtSecret.getBytes(StandardCharsets.UTF_8);
        try {
            Files.createDirectories(this.rootDir);
        } catch (IOException e) {
            throw new StorageException("Failed to initialize local storage directory: " + this.rootDir, e);
        }
    }

    @Override
    public String upload(String key, InputStream inputStream, String contentType, long size) {
        try {
            Path target = resolveSafe(key);
            Files.createDirectories(target.getParent());
            Files.copy(inputStream, target, StandardCopyOption.REPLACE_EXISTING);
            return key;
        } catch (IOException e) {
            throw new StorageException("Failed to store file locally: " + key, e);
        }
    }

    @Override
    public byte[] download(String key) {
        Path target = resolveSafe(key);
        if (!Files.exists(target) || Files.isDirectory(target)) {
            throw new StorageException("File not found in local storage: " + key);
        }
        try {
            return Files.readAllBytes(target);
        } catch (IOException e) {
            throw new StorageException("Failed to read file from local storage: " + key, e);
        }
    }

    @Override
    public void delete(String key) {
        try {
            Path target = resolveSafe(key);
            Files.deleteIfExists(target);
        } catch (IOException e) {
            throw new StorageException("Failed to delete file from local storage: " + key, e);
        }
    }

    @Override
    public String getPresignedUrl(String key, Duration expiry) {
        long expiresAt = Instant.now().plus(expiry).getEpochSecond();
        String signature = sign(key, expiresAt);
        return baseUrl + "/api/storage/objects?key=" +
                URLEncoder.encode(key, StandardCharsets.UTF_8) +
                "&expires=" + expiresAt +
                "&sig=" + URLEncoder.encode(signature, StandardCharsets.UTF_8);
    }

    @Override
    public void deleteByPrefix(String prefix) {
        String normalizedPrefix = prefix.replace("\\", "/");
        if (normalizedPrefix.startsWith("/")) {
            normalizedPrefix = normalizedPrefix.substring(1);
        }
        Path targetDir = resolveSafe(normalizedPrefix.endsWith("/") ? normalizedPrefix + "." : normalizedPrefix);
        Path startDir = Files.isDirectory(targetDir) ? targetDir : targetDir.getParent();
        if (startDir == null || !Files.exists(startDir)) {
            return;
        }
        final String matchPrefix = normalizedPrefix;
        try {
            Files.walkFileTree(startDir, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    String rel = rootDir.relativize(file).toString().replace("\\", "/");
                    if (rel.startsWith(matchPrefix)) {
                        Files.deleteIfExists(file);
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                    if (!dir.equals(rootDir)) {
                        try (var stream = Files.list(dir)) {
                            if (stream.findAny().isEmpty()) {
                                Files.deleteIfExists(dir);
                            }
                        }
                    }
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            throw new StorageException("Failed to delete local objects with prefix: " + prefix, e);
        }
    }

    public boolean isValidSignature(String key, long expiresAt, String signature) {
        if (Instant.now().getEpochSecond() > expiresAt || signature == null) {
            return false;
        }
        String expected = sign(key, expiresAt);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8)
        );
    }

    public String detectContentType(String key) {
        Path target = resolveSafe(key);
        String name = target.getFileName().toString().toLowerCase();
        if (name.endsWith(".m3u8")) return "application/vnd.apple.mpegurl";
        if (name.endsWith(".ts")) return "video/MP2T";
        if (name.endsWith(".mpd")) return "application/dash+xml";
        if (name.endsWith(".m4s")) return "video/iso.segment";
        if (name.endsWith(".mp4")) return "video/mp4";
        if (name.endsWith(".webm")) return "video/webm";
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) return "image/jpeg";
        if (name.endsWith(".png")) return "image/png";
        if (name.endsWith(".webp")) return "image/webp";
        if (name.endsWith(".gif")) return "image/gif";
        try {
            String probed = Files.probeContentType(target);
            if (probed != null) return probed;
        } catch (IOException ignored) {
        }
        return "application/octet-stream";
    }

    private Path resolveSafe(String key) {
        if (key == null || key.isBlank()) {
            throw new StorageException("Storage key must not be blank");
        }
        String clean = key.startsWith("/") ? key.substring(1) : key;
        Path resolved = rootDir.resolve(clean).normalize();
        if (!resolved.startsWith(rootDir)) {
            throw new StorageException("Invalid storage key: " + key);
        }
        return resolved;
    }

    private String sign(String key, long expiresAt) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(signingSecret, "HmacSHA256"));
            byte[] raw = mac.doFinal((key + ":" + expiresAt).getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        } catch (Exception e) {
            throw new StorageException("Failed to sign local storage URL", e);
        }
    }
}
