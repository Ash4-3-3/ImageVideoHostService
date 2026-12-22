package org.ashwin.saas_streamhost.service.social;

import org.ashwin.saas_streamhost.model.SocialAccount;
import org.ashwin.saas_streamhost.model.SocialPlatform;
import org.ashwin.saas_streamhost.model.SocialPost;
import org.ashwin.saas_streamhost.model.SocialPostTarget;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

@Component
public class SandboxSocialPublisher {

    public SocialPublisher.PublishResult publish(SocialAccount account,
                                                 SocialPost post,
                                                 SocialPostTarget target,
                                                 Path mediaFile) throws Exception {
        if (mediaFile == null || !Files.exists(mediaFile) || Files.size(mediaFile) == 0) {
            throw new IllegalStateException("Prepared media file is missing or empty");
        }

        // Validate platform-specific media constraints even in sandbox mode.
        if (account.getPlatform() == SocialPlatform.YOUTUBE
                && post.getMediaType() == org.ashwin.saas_streamhost.model.UsageRecord.ResourceType.IMAGE) {
            throw new IllegalArgumentException("YouTube only supports video uploads");
        }

        String shortId = "sandbox_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String handle = account.getAccountHandle().replace("@", "");

        String url = switch (account.getPlatform()) {
            case YOUTUBE -> target.getPostFormat() == org.ashwin.saas_streamhost.model.SocialPostFormat.SHORT
                    ? "https://youtube.com/shorts/" + shortId
                    : "https://youtu.be/" + shortId;
            case INSTAGRAM -> target.getPostFormat() == org.ashwin.saas_streamhost.model.SocialPostFormat.REEL
                    ? "https://instagram.com/reel/" + shortId
                    : "https://instagram.com/p/" + shortId;
            case TIKTOK -> "https://www.tiktok.com/@" + handle + "/video/" + shortId;
            case X -> "https://x.com/" + handle + "/status/" + shortId;
        };

        return new SocialPublisher.PublishResult(shortId, url);
    }
}
