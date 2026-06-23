package org.ashwin.saas_streamhost.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ashwin.saas_streamhost.Repository.TranscodeJobRepo;
import org.ashwin.saas_streamhost.model.TranscodeJob;
import org.ashwin.saas_streamhost.model.TranscodeStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class TranscodeWorker {

    private final TranscodeJobRepo jobRepo;
    private final TranscodeService transcodeService;

    @Scheduled(fixedDelay = 5000)
    public void pollAndProcess() {
        List<TranscodeJob> queuedJobs = jobRepo.findByStatusOrderByCreatedAtAsc(TranscodeStatus.QUEUED);

        if (queuedJobs.isEmpty()) return;

        TranscodeJob job = queuedJobs.get(0);
        log.info("Processing transcode job {} for video {}", job.getId(), job.getVideoId());

        try {
            transcodeService.processJob(job);
            log.info("Transcode job {} completed successfully", job.getId());
        } catch (Exception e) {
            log.error("Transcode job {} failed: {}", job.getId(), e.getMessage(), e);
        }
    }
}
