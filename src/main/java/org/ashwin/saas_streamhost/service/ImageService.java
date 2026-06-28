package org.ashwin.saas_streamhost.service;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.Repository.ImageRepo;
import org.ashwin.saas_streamhost.exception.ResourceNotFoundException;
import org.ashwin.saas_streamhost.model.Image;
import org.ashwin.saas_streamhost.model.User;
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
public class ImageService {

    private final ImageRepo imageRepo;
    private final S3StorageService storageService;
    private final CdnService cdnService;

    @Value("${app.base-url}")
    private String baseUrl;

    @Transactional(readOnly = true)
    public List<Image> getAllImages(User user) {
        return imageRepo.findByUserId(user.getId());
    }

    @Transactional(readOnly = true)
    public Page<Image> getAllImagesPaged(User user, Pageable pageable) {
        return imageRepo.findByUserId(user.getId(), pageable);
    }

    @Transactional(readOnly = true)
    public Image getImage(Long id) {
        return imageRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Image", id));
    }

    @Transactional
    public Image uploadImage(MultipartFile imageFile, User user) throws IOException {
        Image image = new Image();
        image.setName(imageFile.getOriginalFilename());
        image.setContentType(imageFile.getContentType());
        image.setSize(imageFile.getSize());
        image.setUser(user);

        Image saved = imageRepo.save(image);

        String key = "users/" + user.getId() + "/images/" + saved.getId() + "/" + imageFile.getOriginalFilename();
        storageService.upload(key, imageFile.getInputStream(), imageFile.getContentType(), imageFile.getSize());
        saved.setStorageKey(key);

        String cdnUrl = cdnService.getSignedCdnUrl(key, Duration.ofHours(24));
        saved.setLink(cdnUrl != null ? cdnUrl : baseUrl + "/api/image/view/" + saved.getId());

        return imageRepo.save(saved);
    }

    @Transactional(readOnly = true)
    public byte[] getImageFile(Long id) {
        Image image = getImage(id);
        return storageService.download(image.getStorageKey());
    }

    @Transactional
    public Image updateImage(Long id, MultipartFile imageFile, User user) throws IOException {
        Image image = getImage(id);
        verifyOwnership(image, user);

        if (image.getStorageKey() != null) {
            storageService.delete(image.getStorageKey());
        }

        String key = "users/" + user.getId() + "/images/" + id + "/" + imageFile.getOriginalFilename();
        storageService.upload(key, imageFile.getInputStream(), imageFile.getContentType(), imageFile.getSize());

        image.setStorageKey(key);
        image.setContentType(imageFile.getContentType());
        image.setSize(imageFile.getSize());
        image.setName(imageFile.getOriginalFilename());

        String cdnUrl = cdnService.getSignedCdnUrl(key, Duration.ofHours(24));
        image.setLink(cdnUrl != null ? cdnUrl : baseUrl + "/api/image/view/" + id);

        return imageRepo.save(image);
    }

    @Transactional
    public void deleteImage(Long id, User user) {
        Image image = getImage(id);
        verifyOwnership(image, user);

        if (image.getStorageKey() != null) {
            storageService.delete(image.getStorageKey());
        }

        imageRepo.delete(image);
    }

    private void verifyOwnership(Image image, User user) {
        if (!image.getUser().getId().equals(user.getId())) {
            throw new ResourceNotFoundException("Image", image.getId());
        }
    }
}
