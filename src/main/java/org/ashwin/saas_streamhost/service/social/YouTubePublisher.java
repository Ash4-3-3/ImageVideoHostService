package org.ashwin.saas_streamhost.service.social;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.model.*;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class YouTubePublisher implements SocialPublisher {

    private final SocialPublisherSupport support;

    @Override
    public SocialPlatform platform() {
        return SocialPlatform.YOUTUBE;
    }

    @Override
    public PublishResult publish(SocialAccount account,
                                 SocialPost post,
                                 SocialPostTarget target,
                                 Path mediaFile,
                                 String publicMediaUrl) throws Exception {
        if (post.getMediaType() != UsageRecord.ResourceType.VIDEO) {
            throw new IllegalArgumentException("YouTube requires a video file");
        }

        String accessToken = support.decryptAccessToken(account);
        String title = (post.getMediaTitle() != null && !post.getMediaTitle().isBlank())
                ? post.getMediaTitle()
                : "StreamHost Video";
        if (target.getPostFormat() == SocialPostFormat.SHORT && !title.toLowerCase().contains("#shorts")) {
            title = title + " #Shorts";
        }
        String description = SocialPublisher.buildFullCaption(post, target);

        Map<String, Object> metadata = Map.of(
                "snippet", Map.of(
                        "title", title.length() > 100 ? title.substring(0, 100) : title,
                        "description", description
                ),
                "status", Map.of("privacyStatus", "public")
        );

        byte[] videoBytes = Files.readAllBytes(mediaFile);
        ResponseEntity<Void> initResp = support.client().post()
                .uri("https://www.googleapis.com/upload/youtube/v3/videos?uploadType=resumable&part=snippet,status")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .header("X-Upload-Content-Length", String.valueOf(videoBytes.length))
                .header("X-Upload-Content-Type", "video/mp4")
                .contentType(MediaType.APPLICATION_JSON)
                .body(metadata)
                .retrieve()
                .toBodilessEntity();

        String uploadUrl = initResp.getHeaders().getFirst(HttpHeaders.LOCATION);
        if (uploadUrl == null || uploadUrl.isBlank()) {
            throw new IllegalStateException("YouTube resumable upload did not return a Location header");
        }

        String uploadedRaw = support.client().put()
                .uri(uploadUrl)
                .contentType(MediaType.parseMediaType("video/mp4"))
                .body(videoBytes)
                .retrieve()
                .body(String.class);

        JsonNode json = support.parseJson(uploadedRaw);
        String videoId = json.path("id").asString("");
        if (videoId.isBlank()) {
            throw new IllegalStateException("YouTube upload did not return a video ID");
        }

        String url = target.getPostFormat() == SocialPostFormat.SHORT
                ? "https://youtube.com/shorts/" + videoId
                : "https://youtu.be/" + videoId;
        return new PublishResult(videoId, url);
    }
}
