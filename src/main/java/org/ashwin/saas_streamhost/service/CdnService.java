package org.ashwin.saas_streamhost.service;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.cloudfront.CloudFrontClient;
import software.amazon.awssdk.services.cloudfront.model.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

@Service
@Slf4j
public class CdnService {

    @Value("${cdn.enabled:false}")
    private boolean cdnEnabled;

    @Value("${cdn.base-url:}")
    private String cdnBaseUrl;

    @Value("${cdn.distribution-id:}")
    private String distributionId;

    @Value("${cdn.key-pair-id:}")
    private String keyPairId;

    @Value("${cdn.private-key-path:}")
    private String privateKeyPath;

    private CloudFrontClient cloudFrontClient;
    private PrivateKey signingKey;

    @PostConstruct
    public void init() {
        if (!cdnEnabled) return;

        cloudFrontClient = CloudFrontClient.builder().build();

        if (privateKeyPath != null && !privateKeyPath.isEmpty()) {
            try {
                signingKey = loadPrivateKey(privateKeyPath);
                log.info("CDN signed URLs enabled with key pair: {}", keyPairId);
            } catch (Exception e) {
                log.error("Failed to load CloudFront private key: {}", e.getMessage());
                signingKey = null;
            }
        }

        log.info("CDN enabled: base-url={}", cdnBaseUrl);
    }

    public boolean isEnabled() {
        return cdnEnabled && cdnBaseUrl != null && !cdnBaseUrl.isEmpty();
    }

    public boolean isSignedEnabled() {
        return isEnabled() && signingKey != null && keyPairId != null && !keyPairId.isEmpty();
    }

    public String getCdnUrl(String s3Key) {
        if (!isEnabled() || s3Key == null) return null;
        String base = cdnBaseUrl.endsWith("/") ? cdnBaseUrl : cdnBaseUrl + "/";
        return base + s3Key;
    }

    public String getSignedCdnUrl(String s3Key, Duration expiry) {
        if (!isSignedEnabled() || s3Key == null) {
            return getCdnUrl(s3Key);
        }

        try {
            String resourceUrl = getCdnUrl(s3Key);
            Instant expiresAt = Instant.now().plus(expiry);

            String signedUrl = software.amazon.awssdk.services.cloudfront.CloudFrontUtilities.create()
                    .getSignedUrlWithCannedPolicy(
                            software.amazon.awssdk.services.cloudfront.model.CannedSignerRequest.builder()
                                    .resourceUrl(resourceUrl)
                                    .privateKey(signingKey)
                                    .keyPairId(keyPairId)
                                    .expirationDate(expiresAt)
                                    .build()
                    ).url();

            return signedUrl;
        } catch (Exception e) {
            log.error("Failed to generate signed CDN URL for {}: {}", s3Key, e.getMessage());
            return getCdnUrl(s3Key);
        }
    }

    public void invalidateCache(String... paths) {
        if (!isEnabled() || cloudFrontClient == null ||
                distributionId == null || distributionId.isEmpty()) return;

        try {
            String[] invalidationPaths = new String[paths.length];
            for (int i = 0; i < paths.length; i++) {
                invalidationPaths[i] = paths[i].startsWith("/") ? paths[i] : "/" + paths[i];
            }

            cloudFrontClient.createInvalidation(CreateInvalidationRequest.builder()
                    .distributionId(distributionId)
                    .invalidationBatch(InvalidationBatch.builder()
                            .paths(Paths.builder()
                                    .items(invalidationPaths)
                                    .quantity(invalidationPaths.length)
                                    .build())
                            .callerReference(UUID.randomUUID().toString())
                            .build())
                    .build());

            log.info("CDN cache invalidation requested for {} paths", paths.length);
        } catch (Exception e) {
            log.error("CDN cache invalidation failed: {}", e.getMessage());
        }
    }

    public void invalidateCacheByPrefix(String prefix) {
        String path = prefix.endsWith("*") ? prefix : prefix + "*";
        invalidateCache(path);
    }

    private PrivateKey loadPrivateKey(String path) throws Exception {
        String pemContent = Files.readString(Path.of(path));
        String base64 = pemContent
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replace("-----BEGIN RSA PRIVATE KEY-----", "")
                .replace("-----END RSA PRIVATE KEY-----", "")
                .replaceAll("\\s", "");
        byte[] keyBytes = Base64.getDecoder().decode(base64);
        PKCS8EncodedKeySpec spec = new PKCS8EncodedKeySpec(keyBytes);
        KeyFactory kf = KeyFactory.getInstance("RSA");
        return kf.generatePrivate(spec);
    }
}
