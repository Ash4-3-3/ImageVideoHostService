package org.ashwin.saas_streamhost.controller;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.dto.*;
import org.ashwin.saas_streamhost.model.TranscodeJob;
import org.ashwin.saas_streamhost.model.User;
import org.ashwin.saas_streamhost.model.UsageRecord;
import org.ashwin.saas_streamhost.model.Video;
import org.ashwin.saas_streamhost.service.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.List;

@RestController
@RequestMapping("/api/video")
@RequiredArgsConstructor
public class VideoController {

    private final VideoService videoService;
    private final StorageService storageService;
    private final RateLimitService rateLimitService;
    private final PlanService planService;
    private final UsageTrackingService usageTrackingService;
    private final TranscodeService transcodeService;
    private final CdnService cdnService;

    @PostMapping("/upload")
    public ResponseEntity<VideoResponse> uploadVideo(
            @RequestParam("videoFile") MultipartFile videoFile,
            @RequestParam(value = "title", required = false) String title,
            @RequestParam(value = "description", required = false) String description,
            @AuthenticationPrincipal User user) throws IOException {
        rateLimitService.checkUploadLimit(user);
        planService.checkStorageQuota(user, videoFile.getSize());
        Video saved = videoService.uploadVideo(
                title != null ? title : videoFile.getOriginalFilename(),
                description,
                videoFile,
                user);
        usageTrackingService.recordEvent(user, UsageRecord.EventType.UPLOAD,
                UsageRecord.ResourceType.VIDEO, saved.getId(), saved.getSize());
        return new ResponseEntity<>(VideoResponse.from(saved), HttpStatus.CREATED);
    }

    @GetMapping("/all")
    public ResponseEntity<PagedResponse<VideoResponse>> getAllVideos(
            @AuthenticationPrincipal User user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var result = videoService.getAllVideosPaged(user, PageRequest.of(page, size));
        return ResponseEntity.ok(PagedResponse.from(result, VideoResponse::from));
    }

    @GetMapping("/{id}")
    public ResponseEntity<VideoResponse> getVideo(@PathVariable Long id) {
        return ResponseEntity.ok(VideoResponse.from(videoService.getVideo(id)));
    }

    @GetMapping("/stream/{id}")
    public ResponseEntity<?> streamVideo(@PathVariable Long id) {
        Video video = videoService.getVideo(id);

        if (cdnService.isEnabled()) {
            String url = cdnService.getSignedCdnUrl(video.getStorageKey(), Duration.ofHours(6));
            if (url != null) {
                if (video.getUser() != null) {
                    usageTrackingService.recordEvent(video.getUser(), UsageRecord.EventType.DOWNLOAD,
                            UsageRecord.ResourceType.VIDEO, id, video.getSize());
                }
                return ResponseEntity.status(HttpStatus.FOUND)
                        .location(URI.create(url))
                        .build();
            }
        }

        byte[] data = videoService.getVideoFile(id);
        String contentType = video.getContentType() != null ? video.getContentType() : "video/mp4";

        if (video.getUser() != null) {
            usageTrackingService.recordEvent(video.getUser(), UsageRecord.EventType.DOWNLOAD,
                    UsageRecord.ResourceType.VIDEO, id, video.getSize());
        }

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, contentType)
                .header(HttpHeaders.CACHE_CONTROL, "public, max-age=31536000")
                .body(data);
    }

    @GetMapping("/search")
    public ResponseEntity<PagedResponse<VideoResponse>> searchVideos(
            @RequestParam("q") String keyword,
            @AuthenticationPrincipal User user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var result = videoService.searchUserVideosPaged(user, keyword, PageRequest.of(page, size));
        return ResponseEntity.ok(PagedResponse.from(result, VideoResponse::from));
    }

    @GetMapping("/collection/{collectionId}")
    public ResponseEntity<List<VideoResponse>> getVideosByCollection(@PathVariable Long collectionId) {
        return ResponseEntity.ok(
                videoService.getVideosByCollection(collectionId).stream()
                        .map(VideoResponse::from).toList());
    }

    @PutMapping("/{id}/metadata")
    public ResponseEntity<VideoResponse> updateMetadata(
            @PathVariable Long id,
            @RequestParam(value = "title", required = false) String title,
            @RequestParam(value = "description", required = false) String description,
            @AuthenticationPrincipal User user) {
        Video updated = videoService.updateVideoMetadata(id, title, description, user);
        return ResponseEntity.ok(VideoResponse.from(updated));
    }

    @PutMapping("/{id}/file")
    public ResponseEntity<VideoResponse> replaceFile(
            @PathVariable Long id,
            @RequestParam("videoFile") MultipartFile videoFile,
            @AuthenticationPrincipal User user) throws IOException {
        Video old = videoService.getVideo(id);
        planService.checkStorageQuota(user, videoFile.getSize());
        Video updated = videoService.replaceVideoFile(id, videoFile, user);

        if (old.getStorageKey() != null) {
            cdnService.invalidateCache(old.getStorageKey());
        }

        return ResponseEntity.ok(VideoResponse.from(updated));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<String> deleteVideo(
            @PathVariable Long id,
            @AuthenticationPrincipal User user) {
        Video video = videoService.getVideo(id);
        videoService.deleteVideo(id, user);

        if (video.getHlsMasterKey() != null) {
            String hlsPrefix = video.getHlsMasterKey().replace("master.m3u8", "");
            storageService.deleteByPrefix(hlsPrefix);
            cdnService.invalidateCacheByPrefix(hlsPrefix);
        }
        if (video.getThumbnailKey() != null) {
            storageService.delete(video.getThumbnailKey());
            cdnService.invalidateCache(video.getThumbnailKey());
        }
        if (video.getStorageKey() != null) {
            cdnService.invalidateCache(video.getStorageKey());
        }

        return ResponseEntity.ok("Deleted");
    }

    @GetMapping("/presigned/{id}")
    public ResponseEntity<PresignedUrlResponse> getPresignedUrl(
            @PathVariable Long id,
            @AuthenticationPrincipal User user) {
        Video video = videoService.getVideo(id);

        if (cdnService.isEnabled()) {
            String cdnUrl = cdnService.getSignedCdnUrl(video.getStorageKey(), Duration.ofHours(1));
            if (cdnUrl != null) {
                return ResponseEntity.ok(new PresignedUrlResponse(cdnUrl, 3600));
            }
        }

        String url = storageService.getPresignedUrl(video.getStorageKey(), Duration.ofHours(1));
        return ResponseEntity.ok(new PresignedUrlResponse(url, 3600));
    }

    @PostMapping("/{id}/transcode")
    public ResponseEntity<TranscodeJobResponse> submitTranscode(
            @PathVariable Long id,
            @RequestBody(required = false) TranscodeRequest request,
            @AuthenticationPrincipal User user) {
        if (request == null) {
            request = new TranscodeRequest();
        }
        TranscodeJob job = transcodeService.submitJob(id, user, request);
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(TranscodeJobResponse.from(job, null, null));
    }

    @GetMapping("/{id}/transcode/status")
    public ResponseEntity<TranscodeJobResponse> getTranscodeStatus(
            @PathVariable Long id,
            @AuthenticationPrincipal User user) {
        TranscodeJob job = transcodeService.getLatestJobForVideo(id);
        Video video = videoService.getVideo(id);
        return ResponseEntity.ok(TranscodeJobResponse.from(job,
                video.getHlsPlaylistUrl(), video.getThumbnailUrl()));
    }

    @GetMapping("/{id}/hls")
    public ResponseEntity<Void> getHlsPlaylist(@PathVariable Long id) {
        Video video = videoService.getVideo(id);
        if (video.getHlsMasterKey() == null) {
            return ResponseEntity.notFound().build();
        }

        if (cdnService.isEnabled()) {
            String url = cdnService.getSignedCdnUrl(video.getHlsMasterKey(), Duration.ofHours(6));
            return ResponseEntity.status(HttpStatus.FOUND)
                    .location(URI.create(url))
                    .build();
        }

        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create("/api/video/" + id + "/hls/master.m3u8"))
                .build();
    }

    @GetMapping("/{id}/hls/{*subPath}")
    public ResponseEntity<byte[]> getHlsAsset(
            @PathVariable Long id,
            @PathVariable String subPath) {
        Video video = videoService.getVideo(id);
        if (video.getHlsMasterKey() == null) {
            return ResponseEntity.notFound().build();
        }

        String cleanPath = subPath.startsWith("/") ? subPath.substring(1) : subPath;
        if (cleanPath.isBlank() || cleanPath.contains("..")) {
            return ResponseEntity.badRequest().build();
        }

        String hlsPrefix = video.getHlsMasterKey().replace("master.m3u8", "");
        byte[] data = storageService.download(hlsPrefix + cleanPath);

        String contentType = "application/octet-stream";
        if (cleanPath.endsWith(".m3u8")) {
            contentType = "application/vnd.apple.mpegurl";
        } else if (cleanPath.endsWith(".ts")) {
            contentType = "video/MP2T";
        }

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, contentType)
                .header(HttpHeaders.CACHE_CONTROL, "public, max-age=3600")
                .body(data);
    }

    @GetMapping("/{id}/thumbnail")
    public ResponseEntity<?> getThumbnail(@PathVariable Long id) {
        Video video = videoService.getVideo(id);
        if (video.getThumbnailKey() == null) {
            return ResponseEntity.notFound().build();
        }

        if (cdnService.isEnabled()) {
            String cdnUrl = cdnService.getSignedCdnUrl(video.getThumbnailKey(), Duration.ofHours(6));
            if (cdnUrl != null) {
                return ResponseEntity.status(HttpStatus.FOUND)
                        .location(URI.create(cdnUrl))
                        .build();
            }
        }

        byte[] data = storageService.download(video.getThumbnailKey());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, "image/jpeg")
                .header(HttpHeaders.CACHE_CONTROL, "public, max-age=31536000")
                .body(data);
    }

    @GetMapping("/jobs")
    public ResponseEntity<PagedResponse<TranscodeJobResponse>> getUserJobs(
            @AuthenticationPrincipal User user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var result = transcodeService.getUserJobs(user, PageRequest.of(page, size));
        return ResponseEntity.ok(PagedResponse.from(result,
                job -> TranscodeJobResponse.from(job, null, null)));
    }

    @GetMapping("/jobs/{jobId}")
    public ResponseEntity<TranscodeJobResponse> getJob(
            @PathVariable Long jobId,
            @AuthenticationPrincipal User user) {
        TranscodeJob job = transcodeService.getJob(jobId);
        return ResponseEntity.ok(TranscodeJobResponse.from(job, null, null));
    }
}
