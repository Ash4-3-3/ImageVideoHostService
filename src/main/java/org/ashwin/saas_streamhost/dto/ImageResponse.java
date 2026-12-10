package org.ashwin.saas_streamhost.dto;

import org.ashwin.saas_streamhost.model.Image;

import java.time.LocalDateTime;

public record ImageResponse(
        Long id,
        String name,
        String link,
        String contentType,
        Long size,
        Integer width,
        Integer height,
        String checksumSha256,
        String collectionName,
        String visibility,
        String allowedEmbedDomains,
        Long organizationId,
        String organizationName,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static ImageResponse from(Image image) {
        return new ImageResponse(
                image.getId(),
                image.getName(),
                image.getLink(),
                image.getContentType(),
                image.getSize(),
                image.getWidth(),
                image.getHeight(),
                image.getChecksumSha256(),
                image.getCollection() != null ? image.getCollection().getName() : null,
                image.getVisibility() != null ? image.getVisibility().name() : "UNLISTED",
                image.getAllowedEmbedDomains(),
                image.getOrganization() != null ? image.getOrganization().getId() : null,
                image.getOrganization() != null ? image.getOrganization().getName() : null,
                image.getCreatedAt(),
                image.getUpdatedAt()
        );
    }
}
