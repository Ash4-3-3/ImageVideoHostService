package org.ashwin.saas_streamhost.service.social;

import org.ashwin.saas_streamhost.model.SocialAccount;
import org.ashwin.saas_streamhost.model.SocialPlatform;
import org.ashwin.saas_streamhost.model.SocialPost;
import org.ashwin.saas_streamhost.model.SocialPostTarget;

import java.nio.file.Path;

public interface SocialPublisher {

    SocialPlatform platform();

    PublishResult publish(SocialAccount account,
                          SocialPost post,
                          SocialPostTarget target,
                          Path mediaFile,
                          String publicMediaUrl) throws Exception;

    record PublishResult(String externalPostId, String externalPostUrl) {}

    static String buildFullCaption(SocialPost post, SocialPostTarget target) {
        String base = (target.getCustomCaption() != null && !target.getCustomCaption().isBlank())
                ? target.getCustomCaption().trim()
                : (post.getCaption() != null ? post.getCaption().trim() : "");
        String tags = post.getHashtags() != null ? post.getHashtags().trim() : "";
        if (tags.isEmpty()) return base;
        if (base.isEmpty()) return tags;
        return base + "\n\n" + tags;
    }
}
