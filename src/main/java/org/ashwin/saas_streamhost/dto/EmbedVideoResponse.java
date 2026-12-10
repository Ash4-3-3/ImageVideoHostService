package org.ashwin.saas_streamhost.dto;

import org.ashwin.saas_streamhost.model.Video;

import java.util.Arrays;
import java.util.List;

public record EmbedVideoResponse(
        Long id,
        String title,
        String description,
        String streamUrl,
        String hlsPlaylistUrl,
        String dashManifestUrl,
        String thumbnailUrl,
        List<String> renditions,
        Double duration,
        Integer width,
        Integer height,
        String visibility,
        String allowedEmbedDomains,
        String organizationName
) {
    public static EmbedVideoResponse from(Video video, String effectiveDomains) {
        List<String> renditionList = (video.getAvailableRenditions() != null && !video.getAvailableRenditions().isBlank())
                ? Arrays.asList(video.getAvailableRenditions().split(","))
                : List.of();
        return new EmbedVideoResponse(
                video.getId(),
                video.getTitle(),
                video.getDescription(),
                video.getLink(),
                video.getHlsPlaylistUrl(),
                video.getDashManifestUrl(),
                video.getThumbnailUrl(),
                renditionList,
                video.getDuration(),
                video.getWidth(),
                video.getHeight(),
                video.getVisibility() != null ? video.getVisibility().name() : "UNLISTED",
                effectiveDomains,
                video.getOrganization() != null ? video.getOrganization().getName() : null
        );
    }
}
