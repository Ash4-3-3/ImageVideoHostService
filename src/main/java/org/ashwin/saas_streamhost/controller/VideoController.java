package org.ashwin.saas_streamhost.controller;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.dto.*;
import org.ashwin.saas_streamhost.exception.QuotaExceededException;
import org.ashwin.saas_streamhost.model.OrgRole;
import org.ashwin.saas_streamhost.model.Organization;
import org.ashwin.saas_streamhost.model.PlanLimits;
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
import java.util.Arrays;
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
    private final OrganizationService organizationService;

    @PostMapping("/upload")
    public ResponseEntity<VideoResponse> uploadVideo(
            @RequestParam("videoFile") MultipartFile videoFile,
            @RequestParam(value = "title", required = false) String title,
            @RequestParam(value = "description", required = false) String description,
            @RequestHeader(value = "X-Organization-Id", required = false) Long orgId,
            @AuthenticationPrincipal User user) throws IOException {
        Organization org = organizationService.resolveWorkspace(user, orgId, OrgRole.EDITOR);
        User quotaOwner = organizationService.resolveQuotaOwner(user, org);

        rateLimitService.checkUploadLimit(user);
        planService.checkStorageQuota(quotaOwner, videoFile.getSize());
        Video saved = videoService.uploadVideo(
                title != null ? title : videoFile.getOriginalFilename(),
                description,
                videoFile,
                user,
                orgId);
        usageTrackingService.recordEvent(quotaOwner, UsageRecord.EventType.UPLOAD,
                UsageRecord.ResourceType.VIDEO, saved.getId(), saved.getSize());

        if (PlanLimits.forPlan(quotaOwner.getPlan()).autoTranscodeOnUpload()) {
            try {
                transcodeService.submitJob(saved.getId(), user, new TranscodeRequest());
                saved = videoService.getVideo(saved.getId());
            } catch (QuotaExceededException | IllegalArgumentException ignored) {
                // Keep upload successful even if monthly transcoding quota is exhausted.
            }
        }

        return new ResponseEntity<>(VideoResponse.from(saved), HttpStatus.CREATED);
    }

    @GetMapping("/all")
    public ResponseEntity<PagedResponse<VideoResponse>> getAllVideos(
            @AuthenticationPrincipal User user,
            @RequestHeader(value = "X-Organization-Id", required = false) Long orgId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var result = videoService.getAllVideosPaged(user, orgId, PageRequest.of(page, size));
        return ResponseEntity.ok(PagedResponse.from(result, VideoResponse::from));
    }

    @GetMapping("/{id}")
    public ResponseEntity<VideoResponse> getVideo(
            @PathVariable Long id,
            @AuthenticationPrincipal User viewer) {
        Video video = videoService.getVideo(id);
        videoService.checkReadAccess(video, viewer);
        return ResponseEntity.ok(VideoResponse.from(video));
    }

    @GetMapping("/stream/{id}")
    public ResponseEntity<?> streamVideo(
            @PathVariable Long id,
            @RequestHeader(value = HttpHeaders.RANGE, required = false) String rangeHeader,
            @AuthenticationPrincipal User viewer) {
        Video video = videoService.getVideo(id);
        videoService.checkReadAccess(video, viewer);
        User quotaOwner = organizationService.resolveQuotaOwner(video.getUser(), video.getOrganization());
        String frameAncestors = organizationService.buildFrameAncestorsCsp(
                video.getVisibility(), video.getAllowedEmbedDomains(), video.getOrganization());

        if (cdnService.isEnabled()) {
            String url = cdnService.getSignedCdnUrl(video.getStorageKey(), Duration.ofHours(6));
            if (url != null) {
                if (quotaOwner != null) {
                    usageTrackingService.recordEvent(quotaOwner, UsageRecord.EventType.DOWNLOAD,
                            UsageRecord.ResourceType.VIDEO, id, video.getSize());
                }
                return ResponseEntity.status(HttpStatus.FOUND)
                        .header("Content-Security-Policy", frameAncestors)
                        .location(URI.create(url))
                        .build();
            }
        }

        byte[] data = videoService.getVideoFile(id);
        String contentType = video.getContentType() != null ? video.getContentType() : "video/mp4";
        int totalLength = data.length;

        if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
            String rangeSpec = rangeHeader.substring("bytes=".length()).trim();
            int commaIdx = rangeSpec.indexOf(',');
            if (commaIdx >= 0) {
                rangeSpec = rangeSpec.substring(0, commaIdx).trim();
            }

            long start = 0;
            long end = totalLength - 1L;
            boolean validRange = false;

            if (totalLength > 0 && rangeSpec.contains("-")) {
                String[] parts = rangeSpec.split("-", 2);
                try {
                    if (parts[0].isEmpty()) {
                        long suffixLen = Long.parseLong(parts[1]);
                        if (suffixLen > 0) {
                            start = Math.max(0, totalLength - suffixLen);
                            end = totalLength - 1L;
                            validRange = true;
                        }
                    } else {
                        start = Long.parseLong(parts[0]);
                        end = parts[1].isEmpty() ? totalLength - 1L : Math.min(Long.parseLong(parts[1]), totalLength - 1L);
                        validRange = start >= 0 && start < totalLength && start <= end;
                    }
                } catch (NumberFormatException ignored) {
                    validRange = false;
                }
            }

            if (!validRange) {
                return ResponseEntity.status(HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE)
                        .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                        .header(HttpHeaders.CONTENT_RANGE, "bytes */" + totalLength)
                        .header("Content-Security-Policy", frameAncestors)
                        .build();
            }

            byte[] chunk = Arrays.copyOfRange(data, (int) start, (int) end + 1);
            if (quotaOwner != null) {
                usageTrackingService.recordEvent(quotaOwner, UsageRecord.EventType.DOWNLOAD,
                        UsageRecord.ResourceType.VIDEO, id, (long) chunk.length);
            }

            return ResponseEntity.status(HttpStatus.PARTIAL_CONTENT)
                    .header(HttpHeaders.CONTENT_TYPE, contentType)
                    .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                    .header(HttpHeaders.CONTENT_RANGE, "bytes " + start + "-" + end + "/" + totalLength)
                    .header(HttpHeaders.CONTENT_LENGTH, String.valueOf(chunk.length))
                    .header(HttpHeaders.CACHE_CONTROL, "public, max-age=31536000")
                    .header("Content-Security-Policy", frameAncestors)
                    .body(chunk);
        }

        if (quotaOwner != null) {
            usageTrackingService.recordEvent(quotaOwner, UsageRecord.EventType.DOWNLOAD,
                    UsageRecord.ResourceType.VIDEO, id, video.getSize());
        }

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, contentType)
                .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                .header(HttpHeaders.CONTENT_LENGTH, String.valueOf(totalLength))
                .header(HttpHeaders.CACHE_CONTROL, "public, max-age=31536000")
                .header("Content-Security-Policy", frameAncestors)
                .body(data);
    }

    @GetMapping("/search")
    public ResponseEntity<PagedResponse<VideoResponse>> searchVideos(
            @RequestParam("q") String keyword,
            @RequestHeader(value = "X-Organization-Id", required = false) Long orgId,
            @AuthenticationPrincipal User user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var result = videoService.searchUserVideosPaged(user, orgId, keyword, PageRequest.of(page, size));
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

    @PutMapping("/{id}/settings")
    public ResponseEntity<VideoResponse> updateSettings(
            @PathVariable Long id,
            @RequestBody MediaSettingsRequest request,
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(VideoResponse.from(videoService.updateVideoSettings(id, request, user)));
    }

    @PutMapping("/{id}/file")
    public ResponseEntity<VideoResponse> replaceFile(
            @PathVariable Long id,
            @RequestParam("videoFile") MultipartFile videoFile,
            @AuthenticationPrincipal User user) throws IOException {
        Video old = videoService.getVideo(id);
        User quotaOwner = organizationService.resolveQuotaOwner(user, old.getOrganization());
        planService.checkStorageQuota(quotaOwner, videoFile.getSize());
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
        if (video.getDashManifestKey() != null) {
            String dashPrefix = video.getDashManifestKey().replace("manifest.mpd", "");
            storageService.deleteByPrefix(dashPrefix);
            cdnService.invalidateCacheByPrefix(dashPrefix);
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
        videoService.checkReadAccess(video, user);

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
                .body(TranscodeJobResponse.from(job, null, null, null));
    }

    @GetMapping("/{id}/transcode/status")
    public ResponseEntity<TranscodeJobResponse> getTranscodeStatus(
            @PathVariable Long id,
            @AuthenticationPrincipal User user) {
        Video video = videoService.getVideo(id);
        videoService.checkReadAccess(video, user);
        TranscodeJob job = transcodeService.getLatestJobForVideo(id);
        return ResponseEntity.ok(TranscodeJobResponse.from(job,
                video.getHlsPlaylistUrl(), video.getDashManifestUrl(), video.getThumbnailUrl()));
    }

    @GetMapping("/{id}/hls")
    public ResponseEntity<Void> getHlsPlaylist(
            @PathVariable Long id,
            @AuthenticationPrincipal User viewer) {
        Video video = videoService.getVideo(id);
        videoService.checkReadAccess(video, viewer);
        String csp = organizationService.buildFrameAncestorsCsp(
                video.getVisibility(), video.getAllowedEmbedDomains(), video.getOrganization());
        return redirectManifest(video.getHlsMasterKey(), "/api/video/" + id + "/hls/master.m3u8", csp);
    }

    @GetMapping("/{id}/hls/{*subPath}")
    public ResponseEntity<byte[]> getHlsAsset(
            @PathVariable Long id,
            @PathVariable String subPath,
            @AuthenticationPrincipal User viewer) {
        Video video = videoService.getVideo(id);
        videoService.checkReadAccess(video, viewer);
        if (video.getHlsMasterKey() == null) {
            return ResponseEntity.notFound().build();
        }
        String csp = organizationService.buildFrameAncestorsCsp(
                video.getVisibility(), video.getAllowedEmbedDomains(), video.getOrganization());
        String hlsPrefix = video.getHlsMasterKey().replace("master.m3u8", "");
        return serveStreamAsset(hlsPrefix, subPath, csp);
    }

    @GetMapping("/{id}/dash")
    public ResponseEntity<Void> getDashManifest(
            @PathVariable Long id,
            @AuthenticationPrincipal User viewer) {
        Video video = videoService.getVideo(id);
        videoService.checkReadAccess(video, viewer);
        String csp = organizationService.buildFrameAncestorsCsp(
                video.getVisibility(), video.getAllowedEmbedDomains(), video.getOrganization());
        return redirectManifest(video.getDashManifestKey(), "/api/video/" + id + "/dash/manifest.mpd", csp);
    }

    @GetMapping("/{id}/dash/{*subPath}")
    public ResponseEntity<byte[]> getDashAsset(
            @PathVariable Long id,
            @PathVariable String subPath,
            @AuthenticationPrincipal User viewer) {
        Video video = videoService.getVideo(id);
        videoService.checkReadAccess(video, viewer);
        if (video.getDashManifestKey() == null) {
            return ResponseEntity.notFound().build();
        }
        String csp = organizationService.buildFrameAncestorsCsp(
                video.getVisibility(), video.getAllowedEmbedDomains(), video.getOrganization());
        String dashPrefix = video.getDashManifestKey().replace("manifest.mpd", "");
        return serveStreamAsset(dashPrefix, subPath, csp);
    }

    private ResponseEntity<Void> redirectManifest(String manifestKey, String fallbackPath, String frameAncestors) {
        if (manifestKey == null) {
            return ResponseEntity.notFound().build();
        }
        if (cdnService.isEnabled()) {
            String url = cdnService.getSignedCdnUrl(manifestKey, Duration.ofHours(6));
            return ResponseEntity.status(HttpStatus.FOUND)
                    .header("Content-Security-Policy", frameAncestors)
                    .location(URI.create(url))
                    .build();
        }
        return ResponseEntity.status(HttpStatus.FOUND)
                .header("Content-Security-Policy", frameAncestors)
                .location(URI.create(fallbackPath))
                .build();
    }

    private ResponseEntity<byte[]> serveStreamAsset(String prefix, String subPath, String frameAncestors) {
        String cleanPath = subPath.startsWith("/") ? subPath.substring(1) : subPath;
        if (cleanPath.isBlank() || cleanPath.contains("..")) {
            return ResponseEntity.badRequest().build();
        }

        byte[] data = storageService.download(prefix + cleanPath);

        String contentType = "application/octet-stream";
        if (cleanPath.endsWith(".m3u8")) {
            contentType = "application/vnd.apple.mpegurl";
        } else if (cleanPath.endsWith(".ts")) {
            contentType = "video/MP2T";
        } else if (cleanPath.endsWith(".mpd")) {
            contentType = "application/dash+xml";
        } else if (cleanPath.endsWith(".m4s")) {
            contentType = "video/iso.segment";
        } else if (cleanPath.endsWith(".mp4")) {
            contentType = "video/mp4";
        }

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, contentType)
                .header(HttpHeaders.CACHE_CONTROL, "public, max-age=3600")
                .header("Content-Security-Policy", frameAncestors)
                .body(data);
    }

    @GetMapping("/{id}/thumbnail")
    public ResponseEntity<?> getThumbnail(
            @PathVariable Long id,
            @AuthenticationPrincipal User viewer) {
        Video video = videoService.getVideo(id);
        videoService.checkReadAccess(video, viewer);
        if (video.getThumbnailKey() == null) {
            return ResponseEntity.notFound().build();
        }
        String csp = organizationService.buildFrameAncestorsCsp(
                video.getVisibility(), video.getAllowedEmbedDomains(), video.getOrganization());

        if (cdnService.isEnabled()) {
            String cdnUrl = cdnService.getSignedCdnUrl(video.getThumbnailKey(), Duration.ofHours(6));
            if (cdnUrl != null) {
                return ResponseEntity.status(HttpStatus.FOUND)
                        .header("Content-Security-Policy", csp)
                        .location(URI.create(cdnUrl))
                        .build();
            }
        }

        byte[] data = storageService.download(video.getThumbnailKey());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, "image/jpeg")
                .header(HttpHeaders.CACHE_CONTROL, "public, max-age=31536000")
                .header("Content-Security-Policy", csp)
                .body(data);
    }

    @GetMapping("/jobs")
    public ResponseEntity<PagedResponse<TranscodeJobResponse>> getUserJobs(
            @AuthenticationPrincipal User user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var result = transcodeService.getUserJobs(user, PageRequest.of(page, size));
        return ResponseEntity.ok(PagedResponse.from(result,
                job -> TranscodeJobResponse.from(job, null, null, null)));
    }

    @GetMapping("/jobs/{jobId}")
    public ResponseEntity<TranscodeJobResponse> getJob(
            @PathVariable Long jobId,
            @AuthenticationPrincipal User user) {
        TranscodeJob job = transcodeService.getJob(jobId);
        return ResponseEntity.ok(TranscodeJobResponse.from(job, null, null, null));
    }
}
