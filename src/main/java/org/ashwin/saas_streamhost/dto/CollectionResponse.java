package org.ashwin.saas_streamhost.dto;

import org.ashwin.saas_streamhost.model.Collection;

import java.time.LocalDateTime;

public record CollectionResponse(
        Long id,
        String name,
        String description,
        int imageCount,
        int videoCount,
        String shareToken,
        boolean isPublic,
        Long organizationId,
        String organizationName,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static CollectionResponse from(Collection collection) {
        return new CollectionResponse(
                collection.getId(),
                collection.getName(),
                collection.getDescription(),
                collection.getImages() != null ? collection.getImages().size() : 0,
                collection.getVideos() != null ? collection.getVideos().size() : 0,
                collection.getShareToken(),
                collection.isPublic(),
                collection.getOrganization() != null ? collection.getOrganization().getId() : null,
                collection.getOrganization() != null ? collection.getOrganization().getName() : null,
                collection.getCreatedAt(),
                collection.getUpdatedAt()
        );
    }
}
