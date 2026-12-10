package org.ashwin.saas_streamhost.controller;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.dto.*;
import org.ashwin.saas_streamhost.model.Image;
import org.ashwin.saas_streamhost.model.OrgRole;
import org.ashwin.saas_streamhost.model.Organization;
import org.ashwin.saas_streamhost.model.UsageRecord;
import org.ashwin.saas_streamhost.model.User;
import org.ashwin.saas_streamhost.service.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;

@RestController
@RequestMapping("/api/image")
@RequiredArgsConstructor
public class ImageController {

    private final ImageService imageService;
    private final ImageTransformService transformService;
    private final TransformCacheService cacheService;
    private final StorageService storageService;
    private final RateLimitService rateLimitService;
    private final PlanService planService;
    private final UsageTrackingService usageTrackingService;
    private final CdnService cdnService;
    private final OrganizationService organizationService;

    @GetMapping("/images")
    public ResponseEntity<PagedResponse<ImageResponse>> getImages(
            @AuthenticationPrincipal User user,
            @RequestHeader(value = "X-Organization-Id", required = false) Long orgId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var result = imageService.getAllImagesPaged(user, orgId, PageRequest.of(page, size));
        return ResponseEntity.ok(PagedResponse.from(result, ImageResponse::from));
    }

    @GetMapping("/search")
    public ResponseEntity<PagedResponse<ImageResponse>> searchImages(
            @RequestParam("q") String keyword,
            @RequestHeader(value = "X-Organization-Id", required = false) Long orgId,
            @AuthenticationPrincipal User user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var result = imageService.searchImagesPaged(user, orgId, keyword, PageRequest.of(page, size));
        return ResponseEntity.ok(PagedResponse.from(result, ImageResponse::from));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ImageResponse> getImage(
            @PathVariable Long id,
            @AuthenticationPrincipal User viewer) {
        Image image = imageService.getImage(id);
        imageService.checkReadAccess(image, viewer);
        return ResponseEntity.ok(ImageResponse.from(image));
    }

    @GetMapping("/view/{id}")
    public ResponseEntity<?> viewImage(
            @PathVariable Long id,
            @AuthenticationPrincipal User viewer,
            @RequestParam(required = false) Integer w,
            @RequestParam(required = false) Integer h,
            @RequestParam(required = false) String format,
            @RequestParam(required = false, defaultValue = "80") Integer quality,
            @RequestParam(required = false, defaultValue = "contain") String fit) {

        Image image = imageService.getImage(id);
        imageService.checkReadAccess(image, viewer);
        User quotaOwner = organizationService.resolveQuotaOwner(image.getUser(), image.getOrganization());
        String frameAncestors = organizationService.buildFrameAncestorsCsp(
                image.getVisibility(), image.getAllowedEmbedDomains(), image.getOrganization());

        ImageTransformParams params = new ImageTransformParams();
        params.setWidth(w);
        params.setHeight(h);
        params.setFormat(format);
        params.setQuality(quality);
        params.setFit(fit);

        if (!params.hasTransform()) {
            if (cdnService.isEnabled()) {
                String url = cdnService.getSignedCdnUrl(image.getStorageKey(), Duration.ofHours(6));
                if (url != null) {
                    if (quotaOwner != null) {
                        usageTrackingService.recordEvent(quotaOwner,
                                UsageRecord.EventType.DOWNLOAD,
                                UsageRecord.ResourceType.IMAGE,
                                id, image.getSize());
                    }
                    return ResponseEntity.status(HttpStatus.FOUND)
                            .header("Content-Security-Policy", frameAncestors)
                            .location(URI.create(url))
                            .build();
                }
            }

            byte[] data = imageService.getImageFile(id);
            String ct = image.getContentType() != null ? image.getContentType() : "image/jpeg";

            if (quotaOwner != null) {
                usageTrackingService.recordEvent(quotaOwner,
                        UsageRecord.EventType.DOWNLOAD,
                        UsageRecord.ResourceType.IMAGE,
                        id, image.getSize());
            }

            return ResponseEntity.ok()
                    .header("Cache-Control", "public, max-age=31536000")
                    .header("Content-Security-Policy", frameAncestors)
                    .header("Content-Type", ct)
                    .body(data);
        }

        if (quotaOwner != null) {
            rateLimitService.checkTransformLimit(quotaOwner);
            planService.checkTransformQuota(quotaOwner);
        }

        params.validate();

        Long userId = image.getUser() != null ? image.getUser().getId() : 0;
        String cacheKey = cacheService.buildCacheKey(userId, id, params);

        var cached = cacheService.getCached(userId, id, params);
        if (cached.isPresent()) {
            if (cdnService.isEnabled()) {
                String cdnUrl = cdnService.getSignedCdnUrl(cacheKey, Duration.ofHours(6));
                if (cdnUrl != null) {
                    if (quotaOwner != null) {
                        usageTrackingService.recordEvent(quotaOwner,
                                UsageRecord.EventType.DOWNLOAD,
                                UsageRecord.ResourceType.IMAGE,
                                id, (long) cached.get().length);
                    }
                    return ResponseEntity.status(HttpStatus.FOUND)
                            .header("Content-Security-Policy", frameAncestors)
                            .location(URI.create(cdnUrl))
                            .build();
                }
            }

            String outFormat = transformService.resolveOutputFormat(params.getFormat(), image.getContentType());
            String ct = transformService.toMimeType(outFormat);

            if (quotaOwner != null) {
                usageTrackingService.recordEvent(quotaOwner,
                        UsageRecord.EventType.DOWNLOAD,
                        UsageRecord.ResourceType.IMAGE,
                        id, (long) cached.get().length);
            }

            return ResponseEntity.ok()
                    .header("Cache-Control", "public, max-age=31536000")
                    .header("Content-Security-Policy", frameAncestors)
                    .header("Content-Type", ct)
                    .body(cached.get());
        }

        try {
            byte[] original = imageService.getImageFile(id);
            byte[] transformed = transformService.transform(original, image.getContentType(), params);
            String outFormat = transformService.resolveOutputFormat(params.getFormat(), image.getContentType());
            String ct = transformService.toMimeType(outFormat);

            cacheService.putCache(userId, id, params, transformed, ct);

            if (quotaOwner != null) {
                usageTrackingService.recordEvent(quotaOwner,
                        UsageRecord.EventType.TRANSFORM,
                        UsageRecord.ResourceType.IMAGE,
                        id, (long) transformed.length);
            }

            if (cdnService.isEnabled()) {
                String cdnUrl = cdnService.getSignedCdnUrl(cacheKey, Duration.ofHours(6));
                if (cdnUrl != null) {
                    return ResponseEntity.status(HttpStatus.FOUND)
                            .header("Content-Security-Policy", frameAncestors)
                            .location(URI.create(cdnUrl))
                            .build();
                }
            }

            return ResponseEntity.ok()
                    .header("Cache-Control", "public, max-age=31536000")
                    .header("Content-Security-Policy", frameAncestors)
                    .header("Content-Type", ct)
                    .body(transformed);
        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @PostMapping("/upload")
    public ResponseEntity<ImageResponse> uploadImage(
            @RequestParam("imageFile") MultipartFile imageFile,
            @RequestHeader(value = "X-Organization-Id", required = false) Long orgId,
            @AuthenticationPrincipal User user) throws IOException {
        Organization org = organizationService.resolveWorkspace(user, orgId, OrgRole.EDITOR);
        User quotaOwner = organizationService.resolveQuotaOwner(user, org);
        rateLimitService.checkUploadLimit(user);
        planService.checkStorageQuota(quotaOwner, imageFile.getSize());
        Image uploaded = imageService.uploadImage(imageFile, user, orgId);
        usageTrackingService.recordEvent(quotaOwner,
                UsageRecord.EventType.UPLOAD,
                UsageRecord.ResourceType.IMAGE,
                uploaded.getId(), uploaded.getSize());
        return new ResponseEntity<>(ImageResponse.from(uploaded), HttpStatus.CREATED);
    }

    @PutMapping("/{id}/settings")
    public ResponseEntity<ImageResponse> updateSettings(
            @PathVariable Long id,
            @RequestBody MediaSettingsRequest request,
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(ImageResponse.from(imageService.updateImageSettings(id, request, user)));
    }

    @PutMapping("/update/{id}")
    public ResponseEntity<ImageResponse> updateImage(
            @PathVariable Long id,
            @RequestPart MultipartFile imageFile,
            @AuthenticationPrincipal User user) throws IOException {
        Image old = imageService.getImage(id);
        Long assetUserId = old.getUser() != null ? old.getUser().getId() : user.getId();
        User quotaOwner = organizationService.resolveQuotaOwner(user, old.getOrganization());
        planService.checkStorageQuota(quotaOwner, imageFile.getSize());
        Image updated = imageService.updateImage(id, imageFile, user);
        cacheService.invalidate(assetUserId, id);

        if (old.getStorageKey() != null) {
            cdnService.invalidateCache(old.getStorageKey());
        }
        cdnService.invalidateCacheByPrefix("cache/" + assetUserId + "/images/" + id + "/");

        return ResponseEntity.ok(ImageResponse.from(updated));
    }

    @DeleteMapping("/delete/{id}")
    public ResponseEntity<String> deleteImage(
            @PathVariable Long id,
            @AuthenticationPrincipal User user) {
        Image image = imageService.getImage(id);
        Long assetUserId = image.getUser() != null ? image.getUser().getId() : user.getId();
        imageService.deleteImage(id, user);
        cacheService.invalidate(assetUserId, id);

        if (image.getStorageKey() != null) {
            cdnService.invalidateCache(image.getStorageKey());
        }
        cdnService.invalidateCacheByPrefix("cache/" + assetUserId + "/images/" + id + "/");

        return ResponseEntity.ok("Deleted");
    }

    @GetMapping("/presigned/{id}")
    public ResponseEntity<PresignedUrlResponse> getPresignedUrl(
            @PathVariable Long id,
            @AuthenticationPrincipal User user) {
        Image image = imageService.getImage(id);
        imageService.checkReadAccess(image, user);

        if (cdnService.isEnabled()) {
            String cdnUrl = cdnService.getSignedCdnUrl(image.getStorageKey(), Duration.ofHours(1));
            if (cdnUrl != null) {
                return ResponseEntity.ok(new PresignedUrlResponse(cdnUrl, 3600));
            }
        }

        String url = storageService.getPresignedUrl(image.getStorageKey(), Duration.ofHours(1));
        return ResponseEntity.ok(new PresignedUrlResponse(url, 3600));
    }
}
