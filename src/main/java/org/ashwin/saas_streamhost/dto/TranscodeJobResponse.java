package org.ashwin.saas_streamhost.dto;

import org.ashwin.saas_streamhost.model.TranscodeJob;

import java.time.LocalDateTime;
import java.util.List;

public record TranscodeJobResponse(
        Long id,
        Long videoId,
        String status,
        List<String> renditions,
        Integer inputDurationSecs,
        Integer processingTimeSecs,
        String hlsPlaylistUrl,
        String dashManifestUrl,
        String thumbnailUrl,
        String errorMessage,
        LocalDateTime createdAt,
        LocalDateTime completedAt
) {
    public static TranscodeJobResponse from(TranscodeJob job, String hlsUrl, String dashUrl, String thumbUrl) {
        return new TranscodeJobResponse(
                job.getId(),
                job.getVideoId(),
                job.getStatus().name(),
                job.getRenditions(),
                job.getInputDurationSecs(),
                job.getProcessingTimeSecs(),
                hlsUrl,
                dashUrl,
                thumbUrl,
                job.getErrorMessage(),
                job.getCreatedAt(),
                job.getCompletedAt()
        );
    }
}
