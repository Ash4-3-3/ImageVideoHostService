package org.ashwin.saas_streamhost.dto;

import org.ashwin.saas_streamhost.model.Collection;

public record CollectionResponse(
        Long id,
        String name,
        String description,
        int imageCount,
        int videoCount
) {
    public static CollectionResponse from(Collection collection) {
        return new CollectionResponse(
                collection.getId(),
                collection.getName(),
                collection.getDescription(),
                collection.getImages() != null ? collection.getImages().size() : 0,
                collection.getVideos() != null ? collection.getVideos().size() : 0
        );
    }
}
