package org.ashwin.saas_streamhost.service;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.Repository.CollectionRepo;
import org.ashwin.saas_streamhost.Repository.ImageRepo;
import org.ashwin.saas_streamhost.Repository.VideoRepo;
import org.ashwin.saas_streamhost.dto.ImageResponse;
import org.ashwin.saas_streamhost.dto.SharedCollectionResponse;
import org.ashwin.saas_streamhost.dto.VideoResponse;
import org.ashwin.saas_streamhost.exception.ResourceNotFoundException;
import org.ashwin.saas_streamhost.model.Collection;
import org.ashwin.saas_streamhost.model.Image;
import org.ashwin.saas_streamhost.model.OrgRole;
import org.ashwin.saas_streamhost.model.Organization;
import org.ashwin.saas_streamhost.model.User;
import org.ashwin.saas_streamhost.model.Video;
import org.ashwin.saas_streamhost.model.Visibility;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CollectionService {

    private final ImageRepo imageRepo;
    private final CollectionRepo collectionRepo;
    private final VideoRepo videoRepo;
    private final OrganizationService organizationService;

    @Transactional
    public Collection createCollection(Collection collection, User user) {
        return createCollection(collection, user, null);
    }

    @Transactional
    public Collection createCollection(Collection collection, User user, Long orgId) {
        Organization org = organizationService.resolveWorkspace(user, orgId, OrgRole.EDITOR);
        collection.setUser(user);
        collection.setOrganization(org);
        return collectionRepo.save(collection);
    }

    @Transactional(readOnly = true)
    public List<Collection> getAllCollections(User user) {
        return getAllCollections(user, null);
    }

    @Transactional(readOnly = true)
    public List<Collection> getAllCollections(User user, Long orgId) {
        Organization org = organizationService.resolveWorkspace(user, orgId, OrgRole.VIEWER);
        if (org != null) {
            return collectionRepo.findByOrganizationId(org.getId());
        }
        return collectionRepo.findByUserIdAndOrganizationIsNull(user.getId());
    }

    @Transactional(readOnly = true)
    public Collection getCollection(Long id, User user) {
        return getAccessibleCollection(id, user, OrgRole.VIEWER);
    }

    @Transactional
    public String addImageToCollection(Long collectionId, Long imageId, User user) {
        Collection collection = getAccessibleCollection(collectionId, user, OrgRole.EDITOR);
        Image image = getAccessibleImage(imageId, user, OrgRole.EDITOR);
        image.setCollection(collection);
        imageRepo.save(image);
        return "added";
    }

    @Transactional(readOnly = true)
    public List<Image> getImagesByCollection(Long id, User user) {
        Collection collection = getAccessibleCollection(id, user, OrgRole.VIEWER);
        return collection.getImages();
    }

    @Transactional
    public String removeImage(Long imageId, User user) {
        Image image = getAccessibleImage(imageId, user, OrgRole.EDITOR);
        image.setCollection(null);
        imageRepo.save(image);
        return "Removed from collection";
    }

    @Transactional
    public String addVideoToCollection(Long collectionId, Long videoId, User user) {
        Collection collection = getAccessibleCollection(collectionId, user, OrgRole.EDITOR);
        Video video = getAccessibleVideo(videoId, user, OrgRole.EDITOR);
        video.setCollection(collection);
        videoRepo.save(video);
        return "Video added to collection";
    }

    @Transactional(readOnly = true)
    public List<Video> getVideosByCollection(Long id, User user) {
        Collection collection = getAccessibleCollection(id, user, OrgRole.VIEWER);
        return collection.getVideos();
    }

    @Transactional
    public String removeVideo(Long videoId, User user) {
        Video video = getAccessibleVideo(videoId, user, OrgRole.EDITOR);
        video.setCollection(null);
        videoRepo.save(video);
        return "Video removed from collection";
    }

    @Transactional
    public Collection toggleShare(Long id, boolean isPublic, User user) {
        Collection collection = getAccessibleCollection(id, user, OrgRole.EDITOR);
        collection.setPublic(isPublic);
        if (isPublic && (collection.getShareToken() == null || collection.getShareToken().isBlank())) {
            collection.setShareToken(UUID.randomUUID().toString());
        }
        return collectionRepo.save(collection);
    }

    @Transactional(readOnly = true)
    public SharedCollectionResponse getSharedCollection(String shareToken) {
        Collection collection = collectionRepo.findByShareTokenAndIsPublicTrue(shareToken)
                .orElseThrow(() -> new ResourceNotFoundException("Shared collection not found"));
        List<ImageResponse> images = collection.getImages() != null
                ? collection.getImages().stream()
                    .filter(img -> img.getVisibility() != Visibility.PRIVATE)
                    .map(ImageResponse::from)
                    .toList()
                : List.of();
        List<VideoResponse> videos = collection.getVideos() != null
                ? collection.getVideos().stream()
                    .filter(vid -> vid.getVisibility() != Visibility.PRIVATE)
                    .map(VideoResponse::from)
                    .toList()
                : List.of();
        return new SharedCollectionResponse(
                collection.getId(),
                collection.getName(),
                collection.getDescription(),
                collection.getUser() != null ? collection.getUser().getName() : null,
                collection.getOrganization() != null ? collection.getOrganization().getName() : null,
                images,
                videos,
                collection.getCreatedAt()
        );
    }

    private Image getAccessibleImage(Long imageId, User user, OrgRole minRole) {
        Image image = imageRepo.findById(imageId)
                .orElseThrow(() -> new ResourceNotFoundException("Image", imageId));
        organizationService.checkAssetWriteAccess(image.getUser(), image.getOrganization(), user, minRole);
        return image;
    }

    private Video getAccessibleVideo(Long videoId, User user, OrgRole minRole) {
        Video video = videoRepo.findById(videoId)
                .orElseThrow(() -> new ResourceNotFoundException("Video", videoId));
        organizationService.checkAssetWriteAccess(video.getUser(), video.getOrganization(), user, minRole);
        return video;
    }

    private Collection getAccessibleCollection(Long collectionId, User user, OrgRole minRole) {
        Collection collection = collectionRepo.findById(collectionId)
                .orElseThrow(() -> new ResourceNotFoundException("Collection", collectionId));
        organizationService.checkAssetWriteAccess(collection.getUser(), collection.getOrganization(), user, minRole);
        return collection;
    }
}
