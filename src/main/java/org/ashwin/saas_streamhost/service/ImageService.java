package org.ashwin.saas_streamhost.service;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.Repository.ImageRepo;
import org.ashwin.saas_streamhost.dto.MediaSettingsRequest;
import org.ashwin.saas_streamhost.exception.ResourceNotFoundException;
import org.ashwin.saas_streamhost.model.Image;
import org.ashwin.saas_streamhost.model.OrgRole;
import org.ashwin.saas_streamhost.model.Organization;
import org.ashwin.saas_streamhost.model.User;
import org.ashwin.saas_streamhost.model.Visibility;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Duration;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

@Service
@RequiredArgsConstructor
public class ImageService {

    private final ImageRepo imageRepo;
    private final StorageService storageService;
    private final CdnService cdnService;
    private final OrganizationService organizationService;

    @Value("${app.base-url}")
    private String baseUrl;

    @Transactional(readOnly = true)
    public List<Image> getAllImages(User user) {
        return getAllImages(user, null);
    }

    @Transactional(readOnly = true)
    public List<Image> getAllImages(User user, Long orgId) {
        return getAllImagesPaged(user, orgId, Pageable.unpaged()).getContent();
    }

    @Transactional(readOnly = true)
    public Page<Image> getAllImagesPaged(User user, Pageable pageable) {
        return getAllImagesPaged(user, null, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Image> getAllImagesPaged(User user, Long orgId, Pageable pageable) {
        Organization org = organizationService.resolveWorkspace(user, orgId, OrgRole.VIEWER);
        if (org != null) {
            return imageRepo.findByOrganizationId(org.getId(), pageable);
        }
        return imageRepo.findByUserIdAndOrganizationIsNull(user.getId(), pageable);
    }

    @Transactional(readOnly = true)
    public Page<Image> searchImagesPaged(User user, Long orgId, String keyword, Pageable pageable) {
        Organization org = organizationService.resolveWorkspace(user, orgId, OrgRole.VIEWER);
        if (org != null) {
            return imageRepo.findByOrganizationIdAndNameContainingIgnoreCase(org.getId(), keyword, pageable);
        }
        return imageRepo.findByUserIdAndOrganizationIsNullAndNameContainingIgnoreCase(user.getId(), keyword, pageable);
    }

    @Transactional(readOnly = true)
    public Image getImage(Long id) {
        return imageRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Image", id));
    }

    @Transactional(readOnly = true)
    public void checkReadAccess(Image image, User viewer) {
        organizationService.checkAssetReadAccess(image.getUser(), image.getOrganization(), image.getVisibility(), viewer);
    }

    @Transactional
    public Image uploadImage(MultipartFile imageFile, User user) throws IOException {
        return uploadImage(imageFile, user, null);
    }

    @Transactional
    public Image uploadImage(MultipartFile imageFile, User user, Long orgId) throws IOException {
        Organization org = organizationService.resolveWorkspace(user, orgId, OrgRole.EDITOR);
        byte[] bytes = imageFile.getBytes();
        Image image = new Image();
        image.setName(imageFile.getOriginalFilename());
        image.setContentType(imageFile.getContentType());
        image.setSize((long) bytes.length);
        image.setUser(user);
        image.setOrganization(org);
        image.setVisibility(Visibility.UNLISTED);
        populateImageSpecs(image, bytes);

        Image saved = imageRepo.save(image);

        String key = "users/" + user.getId() + "/images/" + saved.getId() + "/" + imageFile.getOriginalFilename();
        storageService.upload(key, new ByteArrayInputStream(bytes), imageFile.getContentType(), bytes.length);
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
        organizationService.checkAssetWriteAccess(image.getUser(), image.getOrganization(), user, OrgRole.EDITOR);

        if (image.getStorageKey() != null) {
            storageService.delete(image.getStorageKey());
        }

        byte[] bytes = imageFile.getBytes();
        String key = "users/" + user.getId() + "/images/" + id + "/" + imageFile.getOriginalFilename();
        storageService.upload(key, new ByteArrayInputStream(bytes), imageFile.getContentType(), bytes.length);

        image.setStorageKey(key);
        image.setContentType(imageFile.getContentType());
        image.setSize((long) bytes.length);
        image.setName(imageFile.getOriginalFilename());
        populateImageSpecs(image, bytes);

        String cdnUrl = cdnService.getSignedCdnUrl(key, Duration.ofHours(24));
        image.setLink(cdnUrl != null ? cdnUrl : baseUrl + "/api/image/view/" + id);

        return imageRepo.save(image);
    }

    private void populateImageSpecs(Image image, byte[] bytes) {
        image.setChecksumSha256(MediaMetadataUtils.sha256Hex(bytes));
        try {
            BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(bytes));
            if (decoded != null) {
                image.setWidth(decoded.getWidth());
                image.setHeight(decoded.getHeight());
            } else {
                image.setWidth(null);
                image.setHeight(null);
            }
        } catch (IOException e) {
            image.setWidth(null);
            image.setHeight(null);
        }
    }

    @Transactional
    public Image updateImageSettings(Long id, MediaSettingsRequest request, User user) {
        Image image = getImage(id);
        organizationService.checkAssetWriteAccess(image.getUser(), image.getOrganization(), user, OrgRole.EDITOR);
        if (request.visibility() != null) {
            image.setVisibility(request.visibility());
        }
        if (request.allowedEmbedDomains() != null) {
            image.setAllowedEmbedDomains(OrganizationService.normalizeDomains(request.allowedEmbedDomains()));
        }
        return imageRepo.save(image);
    }

    @Transactional
    public void deleteImage(Long id, User user) {
        Image image = getImage(id);
        organizationService.checkAssetWriteAccess(image.getUser(), image.getOrganization(), user, OrgRole.ADMIN);

        if (image.getStorageKey() != null) {
            storageService.delete(image.getStorageKey());
        }

        imageRepo.delete(image);
    }
}
