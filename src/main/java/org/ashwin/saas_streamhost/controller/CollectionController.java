package org.ashwin.saas_streamhost.controller;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.dto.CollectionResponse;
import org.ashwin.saas_streamhost.dto.ImageResponse;
import org.ashwin.saas_streamhost.dto.VideoResponse;
import org.ashwin.saas_streamhost.model.Collection;
import org.ashwin.saas_streamhost.model.Image;
import org.ashwin.saas_streamhost.model.User;
import org.ashwin.saas_streamhost.model.Video;
import org.ashwin.saas_streamhost.service.CollectionService;
import org.ashwin.saas_streamhost.service.PlanService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/collection")
@RequiredArgsConstructor
public class CollectionController {

    private final CollectionService collectionService;
    private final PlanService planService;

    @PostMapping("/create")
    public ResponseEntity<CollectionResponse> createCollection(
            @RequestBody Collection collection,
            @AuthenticationPrincipal User user) {
        planService.checkCollectionQuota(user);
        Collection created = collectionService.createCollection(collection, user);
        return new ResponseEntity<>(CollectionResponse.from(created), HttpStatus.CREATED);
    }

    @GetMapping("/all")
    public ResponseEntity<List<CollectionResponse>> getAllCollections(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(
                collectionService.getAllCollections(user).stream()
                        .map(CollectionResponse::from).toList());
    }

    @PostMapping("/{collectionId}/images/{imageId}")
    public ResponseEntity<String> addImage(
            @PathVariable Long collectionId,
            @PathVariable Long imageId,
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(collectionService.addImageToCollection(collectionId, imageId, user));
    }

    @GetMapping("/{id}/images")
    public ResponseEntity<List<ImageResponse>> getImages(
            @PathVariable Long id,
            @AuthenticationPrincipal User user) {
        List<Image> images = collectionService.getImagesByCollection(id, user);
        return ResponseEntity.ok(images.stream().map(ImageResponse::from).toList());
    }

    @DeleteMapping("/{collectionId}/images/{imageId}")
    public ResponseEntity<String> removeImage(
            @PathVariable Long imageId,
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(collectionService.removeImage(imageId, user));
    }

    @PostMapping("/{collectionId}/videos/{videoId}")
    public ResponseEntity<String> addVideo(
            @PathVariable Long collectionId,
            @PathVariable Long videoId,
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(collectionService.addVideoToCollection(collectionId, videoId, user));
    }

    @GetMapping("/{id}/videos")
    public ResponseEntity<List<VideoResponse>> getVideos(
            @PathVariable Long id,
            @AuthenticationPrincipal User user) {
        List<Video> videos = collectionService.getVideosByCollection(id, user);
        return ResponseEntity.ok(videos.stream().map(VideoResponse::from).toList());
    }

    @DeleteMapping("/{collectionId}/videos/{videoId}")
    public ResponseEntity<String> removeVideo(
            @PathVariable Long videoId,
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(collectionService.removeVideo(videoId, user));
    }
}
