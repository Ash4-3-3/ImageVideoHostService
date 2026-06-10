package org.ashwin.saas_streamhost.dto;

public record PresignedUrlResponse(
        String url,
        long expiresInSeconds
) {
}
