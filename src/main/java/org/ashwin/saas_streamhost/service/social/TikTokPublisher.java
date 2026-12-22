package org.ashwin.saas_streamhost.service.social;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.model.*;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class TikTokPublisher implements SocialPublisher {

    private static final String TIKTOK_API = "https://open.tiktokapis.com/v2";
    private final SocialPublisherSupport support;

    @Override
    public SocialPlatform platform() {
        return SocialPlatform.TIKTOK;
    }

    @Override
    public PublishResult publish(SocialAccount account,
                                 SocialPost post,
                                 SocialPostTarget target,
                                 Path mediaFile,
                                 String publicMediaUrl) throws Exception {
        if (post.getMediaType() != UsageRecord.ResourceType.VIDEO) {
            throw new IllegalArgumentException("TikTok Content Posting upload flow requires a video file");
        }

        String accessToken = support.decryptAccessToken(account);
        byte[] bytes = Files.readAllBytes(mediaFile);
        String caption = SocialPublisher.buildFullCaption(post, target);

        Map<String, Object> initBody = Map.of(
                "post_info", Map.of(
                        "title", caption.length() > 150 ? caption.substring(0, 150) : caption,
                        "privacy_level", "PUBLIC_TO_EVERYONE"
                ),
                "source_info", Map.of(
                        "source", "FILE_UPLOAD",
                        "video_size", bytes.length,
                        "chunk_size", bytes.length,
                        "total_chunk_count", 1
                )
        );

        JsonNode initRes = support.postJson(TIKTOK_API + "/post/publish/video/init/", accessToken, initBody);
        String publishId = initRes.path("data").path("publish_id").asString("");
        String uploadUrl = initRes.path("data").path("upload_url").asString("");
        if (publishId.isBlank() || uploadUrl.isBlank()) {
            throw new IllegalStateException("TikTok init failed: " + initRes);
        }

        support.client().put()
                .uri(uploadUrl)
                .contentType(MediaType.parseMediaType("video/mp4"))
                .header("Content-Range", "bytes 0-" + (bytes.length - 1) + "/" + bytes.length)
                .body(bytes)
                .retrieve()
                .toBodilessEntity();

        String handle = account.getAccountHandle().replace("@", "");
        return new PublishResult(publishId, "https://www.tiktok.com/@" + handle);
    }
}
