package org.ashwin.saas_streamhost.dto;

import org.ashwin.saas_streamhost.model.*;

import java.time.LocalDateTime;
import java.util.List;

public record SocialPostResponse(
        Long id,
        UsageRecord.ResourceType mediaType,
        Long mediaId,
        String mediaTitle,
        String caption,
        String hashtags,
        boolean verticalFormat9x16,
        String verticalCropMode,
        String verticalStorageKey,
        Long organizationId,
        LocalDateTime createdAt,
        List<TargetStatusResponse> targets
) {
    public record TargetStatusResponse(
            Long id,
            Long accountId,
            String accountHandle,
            SocialPlatform platform,
            SocialPostFormat postFormat,
            String customCaption,
            SocialPublishStatus status,
            String externalPostId,
            String externalPostUrl,
            String errorMessage,
            LocalDateTime publishedAt
    ) {
        public static TargetStatusResponse from(SocialPostTarget target) {
            return new TargetStatusResponse(
                    target.getId(),
                    target.getSocialAccount().getId(),
                    target.getSocialAccount().getAccountHandle(),
                    target.getPlatform(),
                    target.getPostFormat(),
                    target.getCustomCaption(),
                    target.getStatus(),
                    target.getExternalPostId(),
                    target.getExternalPostUrl(),
                    target.getErrorMessage(),
                    target.getPublishedAt()
            );
        }
    }

    public static SocialPostResponse from(SocialPost post) {
        return new SocialPostResponse(
                post.getId(),
                post.getMediaType(),
                post.getMediaId(),
                post.getMediaTitle(),
                post.getCaption(),
                post.getHashtags(),
                post.isVerticalFormat9x16(),
                post.getVerticalCropMode(),
                post.getVerticalStorageKey(),
                post.getOrganization() != null ? post.getOrganization().getId() : null,
                post.getCreatedAt(),
                post.getTargets().stream().map(TargetStatusResponse::from).toList()
        );
    }
}
