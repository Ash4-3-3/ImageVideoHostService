package org.ashwin.saas_streamhost.dto;

import org.ashwin.saas_streamhost.model.Video;

import java.time.LocalDateTime;

public record VideoResponse(
        Long id,
        String title,
        String description,
        String link,
        String contentType,
        Long size,
        Double duration,
        String collectionName,
        String transcodeStatus,
        String hlsPlaylistUrl,
        String thumbnailUrl,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static VideoResponse from(Video video) {
        return new VideoResponse(
                video.getId(),
                video.getTitle(),
                video.getDescription(),
                video.getLink(),
                video.getContentType(),
                video.getSize(),
                video.getDuration(),
                video.getCollection() != null ? video.getCollection().getName() : null,
                video.getTranscodeStatus() != null ? video.getTranscodeStatus().name() : null,
                video.getHlsPlaylistUrl(),
                video.getThumbnailUrl(),
                video.getCreatedAt(),
                video.getUpdatedAt()
        );
    }
}
