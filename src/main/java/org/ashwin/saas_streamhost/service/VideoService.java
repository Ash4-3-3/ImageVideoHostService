package org.ashwin.saas_streamhost.service;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.Repository.VideoRepo;
import org.ashwin.saas_streamhost.dto.MediaSettingsRequest;
import org.ashwin.saas_streamhost.exception.ResourceNotFoundException;
import org.ashwin.saas_streamhost.model.OrgRole;
import org.ashwin.saas_streamhost.model.Organization;
import org.ashwin.saas_streamhost.model.User;
import org.ashwin.saas_streamhost.model.Video;
import org.ashwin.saas_streamhost.model.Visibility;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.DigestInputStream;
import java.time.Duration;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

@Service
@RequiredArgsConstructor
public class VideoService {

    private final VideoRepo videoRepo;
    private final StorageService storageService;
    private final CdnService cdnService;
    private final OrganizationService organizationService;

    @Value("${app.base-url}")
    private String baseUrl;

    @Transactional(readOnly = true)
    public List<Video> getAllVideos(User user) {
        return getAllVideos(user, null);
    }

    @Transactional(readOnly = true)
    public List<Video> getAllVideos(User user, Long orgId) {
        return getAllVideosPaged(user, orgId, Pageable.unpaged()).getContent();
    }

    @Transactional(readOnly = true)
    public Page<Video> getAllVideosPaged(User user, Pageable pageable) {
        return getAllVideosPaged(user, null, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Video> getAllVideosPaged(User user, Long orgId, Pageable pageable) {
        Organization org = organizationService.resolveWorkspace(user, orgId, OrgRole.VIEWER);
        if (org != null) {
            return videoRepo.findByOrganizationId(org.getId(), pageable);
        }
        return videoRepo.findByUserIdAndOrganizationIsNull(user.getId(), pageable);
    }

    @Transactional(readOnly = true)
    public Video getVideo(Long id) {
        return videoRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Video", id));
    }

    @Transactional(readOnly = true)
    public void checkReadAccess(Video video, User viewer) {
        organizationService.checkAssetReadAccess(video.getUser(), video.getOrganization(), video.getVisibility(), viewer);
    }

    @Transactional(readOnly = true)
    public List<Video> getVideosByCollection(Long collectionId) {
        return videoRepo.findByCollectionId(collectionId);
    }

    @Transactional(readOnly = true)
    public List<Video> searchVideos(String keyword) {
        return videoRepo.findByTitleContainingIgnoreCase(keyword);
    }

    @Transactional(readOnly = true)
    public Page<Video> searchVideosPaged(String keyword, Pageable pageable) {
        return videoRepo.findByTitleContainingIgnoreCase(keyword, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Video> searchUserVideosPaged(User user, String keyword, Pageable pageable) {
        return searchUserVideosPaged(user, null, keyword, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Video> searchUserVideosPaged(User user, Long orgId, String keyword, Pageable pageable) {
        Organization org = organizationService.resolveWorkspace(user, orgId, OrgRole.VIEWER);
        if (org != null) {
            return videoRepo.findByOrganizationIdAndTitleContainingIgnoreCase(org.getId(), keyword, pageable);
        }
        return videoRepo.findByUserIdAndOrganizationIsNullAndTitleContainingIgnoreCase(user.getId(), keyword, pageable);
    }

    @Transactional
    public Video uploadVideo(String title, String description, MultipartFile videoFile, User user) throws IOException {
        return uploadVideo(title, description, videoFile, user, null);
    }

    @Transactional
    public Video uploadVideo(String title, String description, MultipartFile videoFile, User user, Long orgId) throws IOException {
        Organization org = organizationService.resolveWorkspace(user, orgId, OrgRole.EDITOR);
        Video video = new Video();
        video.setTitle(title);
        video.setDescription(description);
        video.setContentType(videoFile.getContentType());
        video.setSize(videoFile.getSize());
        video.setUser(user);
        video.setOrganization(org);
        video.setVisibility(Visibility.UNLISTED);

        Video saved = videoRepo.save(video);

        String key = "users/" + user.getId() + "/videos/" + saved.getId() + "/" + videoFile.getOriginalFilename();
        DigestInputStream digestIn = MediaMetadataUtils.wrapSha256(videoFile.getInputStream());
        storageService.upload(key, digestIn, videoFile.getContentType(), videoFile.getSize());
        saved.setStorageKey(key);
        saved.setChecksumSha256(MediaMetadataUtils.toHex(digestIn.getMessageDigest()));

        String cdnUrl = cdnService.getSignedCdnUrl(key, Duration.ofHours(24));
        saved.setLink(cdnUrl != null ? cdnUrl : baseUrl + "/api/video/stream/" + saved.getId());

        return videoRepo.save(saved);
    }

    @Transactional(readOnly = true)
    public byte[] getVideoFile(Long id) {
        Video video = getVideo(id);
        return storageService.download(video.getStorageKey());
    }

    @Transactional
    public Video updateVideoMetadata(Long id, String title, String description, User user) {
        Video video = getVideo(id);
        organizationService.checkAssetWriteAccess(video.getUser(), video.getOrganization(), user, OrgRole.EDITOR);

        if (title != null) video.setTitle(title);
        if (description != null) video.setDescription(description);
        return videoRepo.save(video);
    }

    @Transactional
    public Video updateVideoSettings(Long id, MediaSettingsRequest request, User user) {
        Video video = getVideo(id);
        organizationService.checkAssetWriteAccess(video.getUser(), video.getOrganization(), user, OrgRole.EDITOR);
        if (request.visibility() != null) {
            video.setVisibility(request.visibility());
        }
        if (request.allowedEmbedDomains() != null) {
            video.setAllowedEmbedDomains(OrganizationService.normalizeDomains(request.allowedEmbedDomains()));
        }
        return videoRepo.save(video);
    }

    @Transactional
    public Video replaceVideoFile(Long id, MultipartFile videoFile, User user) throws IOException {
        Video video = getVideo(id);
        organizationService.checkAssetWriteAccess(video.getUser(), video.getOrganization(), user, OrgRole.EDITOR);

        if (video.getStorageKey() != null) {
            storageService.delete(video.getStorageKey());
        }

        String key = "users/" + user.getId() + "/videos/" + id + "/" + videoFile.getOriginalFilename();
        DigestInputStream digestIn = MediaMetadataUtils.wrapSha256(videoFile.getInputStream());
        storageService.upload(key, digestIn, videoFile.getContentType(), videoFile.getSize());

        video.setStorageKey(key);
        video.setContentType(videoFile.getContentType());
        video.setSize(videoFile.getSize());
        video.setChecksumSha256(MediaMetadataUtils.toHex(digestIn.getMessageDigest()));
        video.setWidth(null);
        video.setHeight(null);
        video.setVideoCodec(null);
        video.setAudioCodec(null);
        video.setAvailableRenditions(null);
        video.setDuration(null);
        video.setDashManifestKey(null);
        video.setDashManifestUrl(null);

        String cdnUrl = cdnService.getSignedCdnUrl(key, Duration.ofHours(24));
        video.setLink(cdnUrl != null ? cdnUrl : baseUrl + "/api/video/stream/" + id);

        return videoRepo.save(video);
    }

    @Transactional
    public void deleteVideo(Long id, User user) {
        Video video = getVideo(id);
        organizationService.checkAssetWriteAccess(video.getUser(), video.getOrganization(), user, OrgRole.ADMIN);

        if (video.getStorageKey() != null) {
            storageService.delete(video.getStorageKey());
        }

        videoRepo.delete(video);
    }
}
