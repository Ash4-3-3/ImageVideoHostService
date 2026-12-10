package org.ashwin.saas_streamhost.dto;

import org.ashwin.saas_streamhost.model.Video;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

public record VideoResponse(
        Long id,
        String title,
        String description,
        String link,
        String contentType,
        Long size,
        Double duration,
        Integer width,
        Integer height,
        String videoCodec,
        String audioCodec,
        List<String> renditions,
        String checksumSha256,
        String collectionName,
        String transcodeStatus,
        String hlsPlaylistUrl,
        String dashManifestUrl,
        String thumbnailUrl,
        String visibility,
        String allowedEmbedDomains,
        Long organizationId,
        String organizationName,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static VideoResponse from(Video video) {
        List<String> renditionList = (video.getAvailableRenditions() != null && !video.getAvailableRenditions().isBlank())
                ? Arrays.asList(video.getAvailableRenditions().split(","))
                : List.of();
        return new VideoResponse(
                video.getId(),
                video.getTitle(),
                video.getDescription(),
                video.getLink(),
                video.getContentType(),
                video.getSize(),
                video.getDuration(),
                video.getWidth(),
                video.getHeight(),
                video.getVideoCodec(),
                video.getAudioCodec(),
                renditionList,
                video.getChecksumSha256(),
                video.getCollection() != null ? video.getCollection().getName() : null,
                video.getTranscodeStatus() != null ? video.getTranscodeStatus().name() : null,
                video.getHlsPlaylistUrl(),
                video.getDashManifestUrl(),
                video.getThumbnailUrl(),
                video.getVisibility() != null ? video.getVisibility().name() : "UNLISTED",
                video.getAllowedEmbedDomains(),
                video.getOrganization() != null ? video.getOrganization().getId() : null,
                video.getOrganization() != null ? video.getOrganization().getName() : null,
                video.getCreatedAt(),
                video.getUpdatedAt()
        );
    }
}
