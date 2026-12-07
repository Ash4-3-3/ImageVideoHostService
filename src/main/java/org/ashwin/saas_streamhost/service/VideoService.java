package org.ashwin.saas_streamhost.service;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.Repository.VideoRepo;
import org.ashwin.saas_streamhost.exception.ResourceNotFoundException;
import org.ashwin.saas_streamhost.model.User;
import org.ashwin.saas_streamhost.model.Video;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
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

    @Value("${app.base-url}")
    private String baseUrl;

    @Transactional(readOnly = true)
    public List<Video> getAllVideos(User user) {
        return videoRepo.findByUserId(user.getId());
    }

    @Transactional(readOnly = true)
    public Page<Video> getAllVideosPaged(User user, Pageable pageable) {
        return videoRepo.findByUserId(user.getId(), pageable);
    }

    @Transactional(readOnly = true)
    public Video getVideo(Long id) {
        return videoRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Video", id));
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
        return videoRepo.findByUserIdAndTitleContainingIgnoreCase(user.getId(), keyword, pageable);
    }

    @Transactional
    public Video uploadVideo(String title, String description, MultipartFile videoFile, User user) throws IOException {
        Video video = new Video();
        video.setTitle(title);
        video.setDescription(description);
        video.setContentType(videoFile.getContentType());
        video.setSize(videoFile.getSize());
        video.setUser(user);

        Video saved = videoRepo.save(video);

        String key = "users/" + user.getId() + "/videos/" + saved.getId() + "/" + videoFile.getOriginalFilename();
        storageService.upload(key, videoFile.getInputStream(), videoFile.getContentType(), videoFile.getSize());
        saved.setStorageKey(key);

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
        verifyOwnership(video, user);

        if (title != null) video.setTitle(title);
        if (description != null) video.setDescription(description);
        return videoRepo.save(video);
    }

    @Transactional
    public Video replaceVideoFile(Long id, MultipartFile videoFile, User user) throws IOException {
        Video video = getVideo(id);
        verifyOwnership(video, user);

        if (video.getStorageKey() != null) {
            storageService.delete(video.getStorageKey());
        }

        String key = "users/" + user.getId() + "/videos/" + id + "/" + videoFile.getOriginalFilename();
        storageService.upload(key, videoFile.getInputStream(), videoFile.getContentType(), videoFile.getSize());

        video.setStorageKey(key);
        video.setContentType(videoFile.getContentType());
        video.setSize(videoFile.getSize());

        String cdnUrl = cdnService.getSignedCdnUrl(key, Duration.ofHours(24));
        video.setLink(cdnUrl != null ? cdnUrl : baseUrl + "/api/video/stream/" + id);

        return videoRepo.save(video);
    }

    @Transactional
    public void deleteVideo(Long id, User user) {
        Video video = getVideo(id);
        verifyOwnership(video, user);

        if (video.getStorageKey() != null) {
            storageService.delete(video.getStorageKey());
        }

        videoRepo.delete(video);
    }

    private void verifyOwnership(Video video, User user) {
        if (!video.getUser().getId().equals(user.getId())) {
            throw new ResourceNotFoundException("Video", video.getId());
        }
    }
}
