package org.ashwin.saas_streamhost.dto;

import org.ashwin.saas_streamhost.model.Collection;

import java.time.LocalDateTime;
import java.util.List;

public record SharedCollectionResponse(
        Long id,
        String name,
        String description,
        String ownerName,
        String organizationName,
        List<ImageResponse> images,
        List<VideoResponse> videos,
        LocalDateTime createdAt
) {
    public static SharedCollectionResponse from(Collection collection) {
        List<ImageResponse> images = collection.getImages() != null
                ? collection.getImages().stream().map(ImageResponse::from).toList()
                : List.of();
        List<VideoResponse> videos = collection.getVideos() != null
                ? collection.getVideos().stream().map(VideoResponse::from).toList()
                : List.of();
        return new SharedCollectionResponse(
                collection.getId(),
                collection.getName(),
                collection.getDescription(),
                collection.getUser() != null ? collection.getUser().getName() : null,
                collection.getOrganization() != null ? collection.getOrganization().getName() : null,
                images,
                videos,
                collection.getCreatedAt()
        );
    }
}
