package org.ashwin.saas_streamhost.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ashwin.saas_streamhost.Repository.SocialPostTargetRepo;
import org.ashwin.saas_streamhost.model.SocialPostTarget;
import org.ashwin.saas_streamhost.model.SocialPublishStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class SocialPublishWorker {

    private final SocialPostTargetRepo targetRepo;
    private final SocialPublishService publishService;

    @Scheduled(fixedDelay = 3000)
    public void pollAndPublish() {
        List<SocialPostTarget> queued = targetRepo.findByStatusOrderByCreatedAtAsc(SocialPublishStatus.QUEUED);
        if (queued.isEmpty()) return;

        SocialPostTarget target = queued.get(0);
        log.info("Processing social publish target {} ({}) for post {}",
                target.getId(), target.getPlatform(), target.getSocialPost().getId());
        publishService.processTarget(target);
    }
}
