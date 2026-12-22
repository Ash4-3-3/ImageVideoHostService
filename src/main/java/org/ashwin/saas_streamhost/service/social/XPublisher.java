package org.ashwin.saas_streamhost.service.social;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.model.*;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import tools.jackson.databind.JsonNode;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class XPublisher implements SocialPublisher {

    private final SocialPublisherSupport support;

    @Override
    public SocialPlatform platform() {
        return SocialPlatform.X;
    }

    @Override
    public PublishResult publish(SocialAccount account,
                                 SocialPost post,
                                 SocialPostTarget target,
                                 Path mediaFile,
                                 String publicMediaUrl) throws Exception {
        String accessToken = support.decryptAccessToken(account);
        String caption = SocialPublisher.buildFullCaption(post, target);
        if (caption.length() > 280) {
            caption = caption.substring(0, 277) + "...";
        }

        var multipart = new LinkedMultiValueMap<String, Object>();
        multipart.add("media", new FileSystemResource(mediaFile));
        String mediaUploadRaw = support.client().post()
                .uri("https://upload.twitter.com/1.1/media/upload.json")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(multipart)
                .retrieve()
                .body(String.class);

        String mediaId = support.parseJson(mediaUploadRaw).path("media_id_string").asString("");
        if (mediaId.isBlank()) {
            throw new IllegalStateException("X media upload failed");
        }

        JsonNode tweetRes = support.postJson(
                "https://api.twitter.com/2/tweets",
                accessToken,
                Map.of(
                        "text", caption,
                        "media", Map.of("media_ids", List.of(mediaId))
                )
        );
        String tweetId = tweetRes.path("data").path("id").asString("");
        if (tweetId.isBlank()) {
            throw new IllegalStateException("X tweet creation failed");
        }
        String handle = account.getAccountHandle().replace("@", "");
        return new PublishResult(tweetId, "https://x.com/" + handle + "/status/" + tweetId);
    }
}
