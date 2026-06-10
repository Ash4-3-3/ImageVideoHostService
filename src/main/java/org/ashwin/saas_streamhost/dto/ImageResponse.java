package org.ashwin.saas_streamhost.dto;

import org.ashwin.saas_streamhost.model.Image;

import java.time.LocalDateTime;

public record ImageResponse(
        Long id,
        String name,
        String link,
        String contentType,
        Long size,
        String collectionName,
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
                image.getCollection() != null ? image.getCollection().getName() : null,
                image.getCreatedAt(),
                image.getUpdatedAt()
        );
    }
}
