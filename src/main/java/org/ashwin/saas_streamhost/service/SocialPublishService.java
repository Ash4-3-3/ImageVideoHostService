package org.ashwin.saas_streamhost.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ashwin.saas_streamhost.Repository.*;
import org.ashwin.saas_streamhost.dto.SocialPostResponse;
import org.ashwin.saas_streamhost.dto.SocialPublishRequest;
import org.ashwin.saas_streamhost.exception.ResourceNotFoundException;
import org.ashwin.saas_streamhost.model.*;
import org.ashwin.saas_streamhost.service.social.SandboxSocialPublisher;
import org.ashwin.saas_streamhost.service.social.SocialPublisher;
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
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class SocialPublishService {

    private final SocialAccountRepo accountRepo;
    private final SocialPostRepo postRepo;
    private final SocialPostTargetRepo targetRepo;
    private final ImageRepo imageRepo;
    private final VideoRepo videoRepo;
    private final OrganizationService organizationService;
    private final StorageService storageService;
    private final CdnService cdnService;
    private final FFmpegService ffmpegService;
    private final SandboxSocialPublisher sandboxPublisher;
    private final List<SocialPublisher> platformPublishers;

    @Value("${social.mock-mode:true}")
    private boolean mockMode;

    @Value("${transcode.temp-dir:#{systemProperties['java.io.tmpdir'] + '/transcode'}}")
    private String tempDir;

    @Transactional
    public SocialPostResponse submitPublish(User actor, Long orgId, SocialPublishRequest request) {
        Organization org = organizationService.resolveWorkspace(actor, orgId, OrgRole.EDITOR);

        String mediaTitle;
        if (request.getMediaType() == UsageRecord.ResourceType.VIDEO) {
            Video video = videoRepo.findById(request.getMediaId())
                    .orElseThrow(() -> new ResourceNotFoundException("Video", request.getMediaId()));
            verifyWorkspaceOwnership(actor, org, video.getUser(), video.getOrganization(), "Video", video.getId());
            mediaTitle = video.getTitle();
        } else {
            Image image = imageRepo.findById(request.getMediaId())
                    .orElseThrow(() -> new ResourceNotFoundException("Image", request.getMediaId()));
            verifyWorkspaceOwnership(actor, org, image.getUser(), image.getOrganization(), "Image", image.getId());
            mediaTitle = image.getName();
        }

        SocialPost post = new SocialPost();
        post.setUser(actor);
        post.setOrganization(org);
        post.setMediaType(request.getMediaType());
        post.setMediaId(request.getMediaId());
        post.setMediaTitle(mediaTitle);
        post.setCaption(request.getCaption());
        post.setHashtags(request.getHashtags());
        post.setVerticalFormat9x16(request.isVerticalFormat9x16() && request.getMediaType() == UsageRecord.ResourceType.VIDEO);
        post.setVerticalCropMode("crop".equalsIgnoreCase(request.getVerticalCropMode()) ? "crop" : "blur");

        for (SocialPublishRequest.TargetSpec spec : request.getTargets()) {
            SocialAccount account = accountRepo.findById(spec.getAccountId())
                    .orElseThrow(() -> new ResourceNotFoundException("SocialAccount", spec.getAccountId()));
            if (!account.isActive()) {
                throw new IllegalArgumentException("Social account is disconnected: " + account.getAccountHandle());
            }
            verifyWorkspaceOwnership(actor, org, account.getUser(), account.getOrganization(), "SocialAccount", account.getId());

            if (account.getPlatform() == SocialPlatform.YOUTUBE && request.getMediaType() == UsageRecord.ResourceType.IMAGE) {
                throw new IllegalArgumentException("YouTube only supports video uploads");
            }

            SocialPostTarget target = new SocialPostTarget();
            target.setSocialPost(post);
            target.setSocialAccount(account);
            target.setPlatform(account.getPlatform());
            target.setPostFormat(resolveFormat(account.getPlatform(), request.getMediaType(),
                    post.isVerticalFormat9x16(), spec.getPostFormat()));
            target.setCustomCaption(spec.getCustomCaption());
            target.setStatus(SocialPublishStatus.QUEUED);
            post.getTargets().add(target);
        }

        SocialPost saved = postRepo.save(post);
        return SocialPostResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public Page<SocialPostResponse> listPosts(User actor, Long orgId, Pageable pageable) {
        Organization org = organizationService.resolveWorkspace(actor, orgId, OrgRole.VIEWER);
        Page<SocialPost> page = (org != null)
                ? postRepo.findByOrganizationIdOrderByCreatedAtDesc(org.getId(), pageable)
                : postRepo.findByUserIdAndOrganizationIsNullOrderByCreatedAtDesc(actor.getId(), pageable);
        return page.map(SocialPostResponse::from);
    }

    @Transactional
    public SocialPostResponse retryTarget(User actor, Long orgId, Long postId, Long targetId) {
        Organization org = organizationService.resolveWorkspace(actor, orgId, OrgRole.EDITOR);
        SocialPost post = postRepo.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("SocialPost", postId));
        verifyWorkspaceOwnership(actor, org, post.getUser(), post.getOrganization(), "SocialPost", postId);

        SocialPostTarget target = post.getTargets().stream()
                .filter(t -> t.getId().equals(targetId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("SocialPostTarget", targetId));

        if (target.getStatus() != SocialPublishStatus.FAILED) {
            throw new IllegalArgumentException("Only failed targets can be retried");
        }
        target.setStatus(SocialPublishStatus.QUEUED);
        target.setErrorMessage(null);
        targetRepo.save(target);
        return SocialPostResponse.from(post);
    }

    public void processTarget(SocialPostTarget detachedTarget) {
        SocialPostTarget target = targetRepo.findWithDetailsById(detachedTarget.getId())
                .orElseThrow(() -> new ResourceNotFoundException("SocialPostTarget", detachedTarget.getId()));
        Path workDir = null;
        try {
            target.setStatus(SocialPublishStatus.PREPARING);
            target.setErrorMessage(null);
            targetRepo.save(target);

            SocialPost post = target.getSocialPost();
            SocialAccount account = target.getSocialAccount();

            workDir = Path.of(tempDir, "social-post-" + post.getId() + "-target-" + target.getId());
            Files.createDirectories(workDir);

            String sourceStorageKey = resolveMediaStorageKey(post);
            String extension = resolveExtension(post, sourceStorageKey);
            Path preparedFile = workDir.resolve("media" + extension);
            String publishStorageKey = sourceStorageKey;

            if (post.isVerticalFormat9x16() && post.getMediaType() == UsageRecord.ResourceType.VIDEO) {
                if (post.getVerticalStorageKey() != null) {
                    publishStorageKey = post.getVerticalStorageKey();
                    Files.write(preparedFile, storageService.download(publishStorageKey));
                } else {
                    Path rawInput = workDir.resolve("input" + extension);
                    Files.write(rawInput, storageService.download(sourceStorageKey));
                    Path verticalOut = workDir.resolve("vertical.mp4");
                    ffmpegService.transcodeVertical9x16(rawInput, verticalOut, post.getVerticalCropMode());

                    byte[] verticalBytes = Files.readAllBytes(verticalOut);
                    publishStorageKey = "social/vertical/" + post.getId() + "/vertical.mp4";
                    storageService.upload(publishStorageKey, new ByteArrayInputStream(verticalBytes),
                            "video/mp4", verticalBytes.length);
                    post.setVerticalStorageKey(publishStorageKey);
                    postRepo.save(post);
                    preparedFile = verticalOut;
                }
            } else {
                Files.write(preparedFile, storageService.download(sourceStorageKey));
            }

            target.setStatus(SocialPublishStatus.PUBLISHING);
            targetRepo.save(target);

            String publicMediaUrl = resolvePublicUrl(publishStorageKey);
            SocialPublisher.PublishResult result;
            if (mockMode || account.isSandbox()) {
                result = sandboxPublisher.publish(account, post, target, preparedFile);
            } else {
                Map<SocialPlatform, SocialPublisher> publisherMap = platformPublishers.stream()
                        .collect(Collectors.toMap(SocialPublisher::platform, Function.identity()));
                SocialPublisher publisher = publisherMap.get(account.getPlatform());
                if (publisher == null) {
                    throw new IllegalStateException("No publisher available for " + account.getPlatform());
                }
                result = publisher.publish(account, post, target, preparedFile, publicMediaUrl);
            }

            target.setStatus(SocialPublishStatus.PUBLISHED);
            target.setExternalPostId(result.externalPostId());
            target.setExternalPostUrl(result.externalPostUrl());
            target.setPublishedAt(LocalDateTime.now());
            targetRepo.save(target);
        } catch (Exception e) {
            log.error("Social publish target {} failed: {}", target.getId(), e.getMessage());
            target.setStatus(SocialPublishStatus.FAILED);
            target.setErrorMessage(e.getMessage() != null ? e.getMessage() : "Publish failed");
            targetRepo.save(target);
        } finally {
            if (workDir != null) {
                deleteDirectoryQuietly(workDir);
            }
        }
    }

    private String resolveMediaStorageKey(SocialPost post) {
        if (post.getMediaType() == UsageRecord.ResourceType.VIDEO) {
            return videoRepo.findById(post.getMediaId())
                    .map(Video::getStorageKey)
                    .orElseThrow(() -> new ResourceNotFoundException("Video", post.getMediaId()));
        }
        return imageRepo.findById(post.getMediaId())
                .map(Image::getStorageKey)
                .orElseThrow(() -> new ResourceNotFoundException("Image", post.getMediaId()));
    }

    private String resolveExtension(SocialPost post, String storageKey) {
        if (storageKey != null && storageKey.contains(".")) {
            return storageKey.substring(storageKey.lastIndexOf('.'));
        }
        return post.getMediaType() == UsageRecord.ResourceType.VIDEO ? ".mp4" : ".jpg";
    }

    private String resolvePublicUrl(String storageKey) {
        String cdnUrl = cdnService.getSignedCdnUrl(storageKey, Duration.ofHours(6));
        if (cdnUrl != null) {
            return cdnUrl;
        }
        return storageService.getPresignedUrl(storageKey, Duration.ofHours(6));
    }

    private SocialPostFormat resolveFormat(SocialPlatform platform,
                                           UsageRecord.ResourceType mediaType,
                                           boolean vertical,
                                           SocialPostFormat requested) {
        if (requested != null) {
            return requested;
        }
        return switch (platform) {
            case YOUTUBE -> vertical ? SocialPostFormat.SHORT : SocialPostFormat.POST;
            case INSTAGRAM -> mediaType == UsageRecord.ResourceType.VIDEO ? SocialPostFormat.REEL : SocialPostFormat.POST;
            case TIKTOK -> SocialPostFormat.TIKTOK;
            case X -> SocialPostFormat.POST;
        };
    }

    private void verifyWorkspaceOwnership(User actor, Organization activeOrg,
                                          User owner, Organization assetOrg,
                                          String resourceName, Long resourceId) {
        if (activeOrg != null) {
            if (assetOrg == null || !assetOrg.getId().equals(activeOrg.getId())) {
                throw new ResourceNotFoundException(resourceName, resourceId);
            }
        } else {
            if (assetOrg != null || !owner.getId().equals(actor.getId())) {
                throw new ResourceNotFoundException(resourceName, resourceId);
            }
        }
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
