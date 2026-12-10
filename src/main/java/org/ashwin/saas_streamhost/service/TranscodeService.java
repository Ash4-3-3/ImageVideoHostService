package org.ashwin.saas_streamhost.service;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.Repository.TranscodeJobRepo;
import org.ashwin.saas_streamhost.Repository.VideoRepo;
import org.ashwin.saas_streamhost.dto.TranscodeRequest;
import org.ashwin.saas_streamhost.exception.QuotaExceededException;
import org.ashwin.saas_streamhost.exception.ResourceNotFoundException;
import org.ashwin.saas_streamhost.model.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TranscodeService {

    private final TranscodeJobRepo jobRepo;
    private final VideoRepo videoRepo;
    private final StorageService storageService;
    private final FFmpegService ffmpegService;
    private final UsageTrackingService usageTrackingService;
    private final CdnService cdnService;
    private final OrganizationService organizationService;

    @Value("${transcode.temp-dir:#{systemProperties['java.io.tmpdir'] + '/transcode'}}")
    private String tempDir;

    @Value("${app.base-url}")
    private String baseUrl;

    @Transactional
    public TranscodeJob submitJob(Long videoId, User user, TranscodeRequest request) {
        Video video = videoRepo.findById(videoId)
                .orElseThrow(() -> new ResourceNotFoundException("Video", videoId));

        organizationService.checkAssetWriteAccess(video.getUser(), video.getOrganization(), user, OrgRole.EDITOR);

        if (video.getTranscodeStatus() == TranscodeStatus.QUEUED
                || video.getTranscodeStatus() == TranscodeStatus.PROCESSING) {
            throw new IllegalArgumentException("A transcode job is already in progress for this video");
        }

        User quotaOwner = organizationService.resolveQuotaOwner(user, video.getOrganization());
        PlanLimits limits = PlanLimits.forPlan(quotaOwner.getPlan());
        checkTranscodeQuota(quotaOwner, limits);

        List<FFmpegService.Rendition> renditions = FFmpegService.resolveRenditions(
                request != null ? request.getRenditions() : null);

        TranscodeJob job = new TranscodeJob();
        job.setVideoId(videoId);
        job.setUserId(quotaOwner.getId());
        job.setStatus(TranscodeStatus.QUEUED);
        job.setRenditions(renditions.stream().map(FFmpegService.Rendition::name).toList());

        video.setTranscodeStatus(TranscodeStatus.QUEUED);
        videoRepo.save(video);

        return jobRepo.save(job);
    }

    private void checkTranscodeQuota(User user, PlanLimits limits) {
        if (limits.isUnlimitedTranscoding()) return;

        YearMonth ym = YearMonth.now();
        LocalDateTime from = ym.atDay(1).atStartOfDay();
        LocalDateTime to = ym.atEndOfMonth().atTime(23, 59, 59);

        long usedSecs = jobRepo.sumTranscodedSecondsInPeriod(user.getId(), from, to);
        long usedMinutes = usedSecs / 60;

        if (usedMinutes >= limits.maxTranscodeMinutesPerMonth()) {
            throw new QuotaExceededException("transcoding minutes", user.getPlan(),
                    limits.maxTranscodeMinutesPerMonth(), usedMinutes);
        }
    }

    public void processJob(TranscodeJob job) {
        Path workDir = null;
        try {
            job.setStatus(TranscodeStatus.PROCESSING);
            job.setStartedAt(LocalDateTime.now());
            jobRepo.save(job);

            Video video = videoRepo.findById(job.getVideoId())
                    .orElseThrow(() -> new ResourceNotFoundException("Video", job.getVideoId()));
            video.setTranscodeStatus(TranscodeStatus.PROCESSING);
            videoRepo.save(video);

            workDir = Path.of(tempDir, "job-" + job.getId());
            Files.createDirectories(workDir);

            Path inputFile = workDir.resolve("input" + guessExtension(video.getContentType()));
            byte[] videoData = storageService.download(video.getStorageKey());
            Files.write(inputFile, videoData);

            FFmpegService.ProbeResult probeResult = ffmpegService.probe(inputFile);
            job.setInputDurationSecs(probeResult.durationSecs());

            User user = organizationService.resolveQuotaOwner(video.getUser(), video.getOrganization());
            PlanLimits limits = PlanLimits.forPlan(user.getPlan());
            if (probeResult.durationSecs() > limits.maxInputDurationSecs()) {
                throw new IllegalArgumentException(
                        "Video duration " + probeResult.durationSecs() + "s exceeds your plan limit of " +
                                limits.maxInputDurationSecs() + "s");
            }

            List<FFmpegService.Rendition> renditions = FFmpegService.resolveRenditions(job.getRenditions());

            List<FFmpegService.Rendition> applicableRenditions = renditions.stream()
                    .filter(r -> r.height() <= probeResult.height() || r.height() <= 360)
                    .toList();
            if (applicableRenditions.isEmpty()) {
                applicableRenditions = List.of(renditions.get(0));
            }

            Path hlsDir = workDir.resolve("hls");
            ffmpegService.transcodeToHls(inputFile, hlsDir, applicableRenditions);

            String s3Prefix = "users/" + job.getUserId() + "/videos/" + job.getVideoId() + "/hls/";
            replaceOutputDirectory(hlsDir, s3Prefix);

            String masterKey = s3Prefix + "master.m3u8";
            job.setHlsMasterKey(masterKey);

            Path dashDir = workDir.resolve("dash");
            boolean hasAudio = probeResult.audioCodec() != null && !"unknown".equals(probeResult.audioCodec());
            ffmpegService.transcodeToDash(inputFile, dashDir, applicableRenditions, hasAudio);

            String dashPrefix = "users/" + job.getUserId() + "/videos/" + job.getVideoId() + "/dash/";
            replaceOutputDirectory(dashDir, dashPrefix);

            String dashKey = dashPrefix + "manifest.mpd";
            job.setDashManifestKey(dashKey);
            job.setRenditions(applicableRenditions.stream().map(FFmpegService.Rendition::name).toList());

            Path thumbPath = workDir.resolve("thumbnail.jpg");
            int thumbTime = Math.min(2, probeResult.durationSecs() / 2);
            ffmpegService.extractThumbnail(inputFile, thumbPath, thumbTime);

            String thumbKey = "users/" + job.getUserId() + "/videos/" + job.getVideoId() + "/thumbnails/thumb.jpg";
            byte[] thumbData = Files.readAllBytes(thumbPath);
            storageService.upload(thumbKey, new ByteArrayInputStream(thumbData), "image/jpeg", thumbData.length);
            job.setThumbnailKey(thumbKey);

            long processingMs = Duration.between(job.getStartedAt(), LocalDateTime.now()).toMillis();
            job.setProcessingTimeSecs((int) (processingMs / 1000));
            job.setStatus(TranscodeStatus.COMPLETED);
            job.setCompletedAt(LocalDateTime.now());
            jobRepo.save(job);

            video.setHlsMasterKey(masterKey);
            video.setDashManifestKey(dashKey);
            video.setThumbnailKey(thumbKey);

            String hlsCdn = cdnService.getSignedCdnUrl(masterKey, Duration.ofHours(24));
            video.setHlsPlaylistUrl(hlsCdn != null ? hlsCdn : baseUrl + "/api/video/" + video.getId() + "/hls/master.m3u8");

            String dashCdn = cdnService.getSignedCdnUrl(dashKey, Duration.ofHours(24));
            video.setDashManifestUrl(dashCdn != null ? dashCdn : baseUrl + "/api/video/" + video.getId() + "/dash/manifest.mpd");

            String thumbCdn = cdnService.getSignedCdnUrl(thumbKey, Duration.ofHours(24));
            video.setThumbnailUrl(thumbCdn != null ? thumbCdn : baseUrl + "/api/video/" + video.getId() + "/thumbnail");

            video.setTranscodeStatus(TranscodeStatus.COMPLETED);
            if (video.getDuration() == null) {
                video.setDuration((double) probeResult.durationSecs());
            }
            if (probeResult.width() > 0) {
                video.setWidth(probeResult.width());
            }
            if (probeResult.height() > 0) {
                video.setHeight(probeResult.height());
            }
            video.setVideoCodec(probeResult.videoCodec());
            video.setAudioCodec(probeResult.audioCodec());
            video.setAvailableRenditions(String.join(",",
                    applicableRenditions.stream().map(FFmpegService.Rendition::name).toList()));
            videoRepo.save(video);

            usageTrackingService.recordEvent(user, UsageRecord.EventType.TRANSCODE,
                    UsageRecord.ResourceType.VIDEO, video.getId(), video.getSize());

        } catch (Exception e) {
            job.setStatus(TranscodeStatus.FAILED);
            job.setErrorMessage(e.getMessage());
            job.setCompletedAt(LocalDateTime.now());
            jobRepo.save(job);

            videoRepo.findById(job.getVideoId()).ifPresent(v -> {
                v.setTranscodeStatus(TranscodeStatus.FAILED);
                videoRepo.save(v);
            });

        } finally {
            if (workDir != null) {
                deleteDirectoryQuietly(workDir);
            }
        }
    }

    @Transactional(readOnly = true)
    public TranscodeJob getJob(Long jobId) {
        return jobRepo.findById(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("TranscodeJob", jobId));
    }

    @Transactional(readOnly = true)
    public TranscodeJob getLatestJobForVideo(Long videoId) {
        return jobRepo.findTopByVideoIdOrderByCreatedAtDesc(videoId)
                .orElseThrow(() -> new ResourceNotFoundException("No transcode job found for video " + videoId));
    }

    @Transactional(readOnly = true)
    public Page<TranscodeJob> getUserJobs(User user, Pageable pageable) {
        return jobRepo.findByUserIdOrderByCreatedAtDesc(user.getId(), pageable);
    }

    private void replaceOutputDirectory(Path dir, String s3Prefix) throws IOException {
        storageService.deleteByPrefix(s3Prefix);
        uploadDirectory(dir, s3Prefix);
        cdnService.invalidateCacheByPrefix(s3Prefix);
    }

    private void uploadDirectory(Path dir, String s3Prefix) throws IOException {
        Files.walkFileTree(dir, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                String relativePath = dir.relativize(file).toString().replace("\\", "/");
                String key = s3Prefix + relativePath;
                String contentType = guessContentType(file.getFileName().toString());
                byte[] data = Files.readAllBytes(file);
                storageService.upload(key, new ByteArrayInputStream(data), contentType, data.length);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private String guessContentType(String filename) {
        if (filename.endsWith(".m3u8")) return "application/vnd.apple.mpegurl";
        if (filename.endsWith(".ts")) return "video/MP2T";
        if (filename.endsWith(".mpd")) return "application/dash+xml";
        if (filename.endsWith(".m4s")) return "video/iso.segment";
        if (filename.endsWith(".mp4")) return "video/mp4";
        if (filename.endsWith(".jpg") || filename.endsWith(".jpeg")) return "image/jpeg";
        return "application/octet-stream";
    }

    private String guessExtension(String contentType) {
        if (contentType == null) return ".mp4";
        return switch (contentType) {
            case "video/mp4" -> ".mp4";
            case "video/webm" -> ".webm";
            case "video/quicktime" -> ".mov";
            case "video/x-msvideo" -> ".avi";
            case "video/x-matroska" -> ".mkv";
            default -> ".mp4";
        };
    }

    private void deleteDirectoryQuietly(Path dir) {
        try {
            Files.walkFileTree(dir, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    Files.deleteIfExists(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path d, IOException exc) throws IOException {
                    Files.deleteIfExists(d);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException ignored) {
        }
    }
}
