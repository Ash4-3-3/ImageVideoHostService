package org.ashwin.saas_streamhost.service.social;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.model.*;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class InstagramPublisher implements SocialPublisher {

    private static final String GRAPH_BASE = "https://graph.facebook.com/v21.0";
    private final SocialPublisherSupport support;

    @Override
    public SocialPlatform platform() {
        return SocialPlatform.INSTAGRAM;
    }

    @Override
    public PublishResult publish(SocialAccount account,
                                 SocialPost post,
                                 SocialPostTarget target,
                                 Path mediaFile,
                                 String publicMediaUrl) throws Exception {
        if (publicMediaUrl == null || !publicMediaUrl.startsWith("https://")) {
            throw new IllegalStateException(
                    "Instagram Graph API requires a publicly reachable HTTPS media URL (configure CloudFront/S3 or use Sandbox mode locally)");
        }

        String accessToken = support.decryptAccessToken(account);
        String caption = SocialPublisher.buildFullCaption(post, target);

        Map<String, String> containerForm = new HashMap<>();
        containerForm.put("access_token", accessToken);
        containerForm.put("caption", caption);
        if (post.getMediaType() == UsageRecord.ResourceType.VIDEO) {
            containerForm.put("media_type", "REELS");
            containerForm.put("video_url", publicMediaUrl);
        } else {
            containerForm.put("image_url", publicMediaUrl);
        }

        JsonNode containerRes = support.postForm(
                GRAPH_BASE + "/" + account.getExternalAccountId() + "/media", containerForm);
        String creationId = containerRes.path("id").asString("");
        if (creationId.isBlank()) {
            throw new IllegalStateException("Instagram media container creation failed");
        }

        if (post.getMediaType() == UsageRecord.ResourceType.VIDEO) {
            waitForContainerReady(creationId, accessToken);
        }

        JsonNode publishRes = support.postForm(
                GRAPH_BASE + "/" + account.getExternalAccountId() + "/media_publish",
                Map.of("creation_id", creationId, "access_token", accessToken)
        );
        String mediaId = publishRes.path("id").asString(creationId);
        return new PublishResult(mediaId, "https://www.instagram.com/p/" + mediaId + "/");
    }

    private void waitForContainerReady(String containerId, String accessToken) throws InterruptedException {
        for (int i = 0; i < 15; i++) {
            JsonNode status = support.getJson(
                    GRAPH_BASE + "/" + containerId + "?fields=status_code&access_token=" + accessToken,
                    accessToken
            );
            String code = status.path("status_code").asString("");
            if ("FINISHED".equalsIgnoreCase(code)) {
                return;
            }
            if ("ERROR".equalsIgnoreCase(code)) {
                throw new IllegalStateException("Instagram failed to process uploaded video container");
            }
            Thread.sleep(2000);
        }
        throw new IllegalStateException("Timed out waiting for Instagram container processing");
    }
}
