package org.ashwin.saas_streamhost.service;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.Repository.CollectionRepo;
import org.ashwin.saas_streamhost.Repository.ImageRepo;
import org.ashwin.saas_streamhost.Repository.VideoRepo;
import org.ashwin.saas_streamhost.exception.ResourceNotFoundException;
import org.ashwin.saas_streamhost.model.Collection;
import org.ashwin.saas_streamhost.model.Image;
import org.ashwin.saas_streamhost.model.User;
import org.ashwin.saas_streamhost.model.Video;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CollectionService {

    private final ImageRepo imageRepo;
    private final CollectionRepo collectionRepo;
    private final VideoRepo videoRepo;

    @Transactional
    public Collection createCollection(Collection collection, User user) {
        collection.setUser(user);
        return collectionRepo.save(collection);
    }

    @Transactional(readOnly = true)
    public List<Collection> getAllCollections(User user) {
        return collectionRepo.findByUserId(user.getId());
    }

    @Transactional
    public String addImageToCollection(Long collectionId, Long imageId, User user) {
        Collection collection = getOwnedCollection(collectionId, user);
        Image image = getOwnedImage(imageId, user);
        image.setCollection(collection);
        imageRepo.save(image);
        return "added";
    }

    @Transactional(readOnly = true)
    public List<Image> getImagesByCollection(Long id, User user) {
        Collection collection = getOwnedCollection(id, user);
        return collection.getImages();
    }

    @Transactional
    public String removeImage(Long imageId, User user) {
        Image image = getOwnedImage(imageId, user);
        image.setCollection(null);
        imageRepo.save(image);
        return "Removed from collection";
    }

    @Transactional
    public String addVideoToCollection(Long collectionId, Long videoId, User user) {
        Collection collection = getOwnedCollection(collectionId, user);
        Video video = getOwnedVideo(videoId, user);
        video.setCollection(collection);
        videoRepo.save(video);
        return "Video added to collection";
    }

    @Transactional(readOnly = true)
    public List<Video> getVideosByCollection(Long id, User user) {
        Collection collection = getOwnedCollection(id, user);
        return collection.getVideos();
    }

    @Transactional
    public String removeVideo(Long videoId, User user) {
        Video video = getOwnedVideo(videoId, user);
        video.setCollection(null);
        videoRepo.save(video);
        return "Video removed from collection";
    }

    private Image getOwnedImage(Long imageId, User user) {
        Image image = imageRepo.findById(imageId)
                .orElseThrow(() -> new ResourceNotFoundException("Image", imageId));
        if (!image.getUser().getId().equals(user.getId())) {
            throw new ResourceNotFoundException("Image", imageId);
        }
        return image;
    }

    private Video getOwnedVideo(Long videoId, User user) {
        Video video = videoRepo.findById(videoId)
                .orElseThrow(() -> new ResourceNotFoundException("Video", videoId));
        if (!video.getUser().getId().equals(user.getId())) {
            throw new ResourceNotFoundException("Video", videoId);
        }
        return video;
    }

    private Collection getOwnedCollection(Long collectionId, User user) {
        Collection collection = collectionRepo.findById(collectionId)
                .orElseThrow(() -> new ResourceNotFoundException("Collection", collectionId));
        if (!collection.getUser().getId().equals(user.getId())) {
            throw new ResourceNotFoundException("Collection", collectionId);
        }
        return collection;
    }
}
