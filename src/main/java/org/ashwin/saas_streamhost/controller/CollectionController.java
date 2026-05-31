package org.ashwin.saas_streamhost.controller;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.model.Collection;
import org.ashwin.saas_streamhost.model.User;
import org.ashwin.saas_streamhost.service.CollectionService;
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

    @PostMapping("/create")
    public ResponseEntity<Collection> createCollection(
            @RequestBody Collection collection,
            @AuthenticationPrincipal User user) {
        return new ResponseEntity<>(collectionService.createCollection(collection, user), HttpStatus.CREATED);
    }

    @GetMapping("/all")
    public ResponseEntity<List<Collection>> getAllCollections(@AuthenticationPrincipal User user) {
        return new ResponseEntity<>(collectionService.getAllCollections(user), HttpStatus.OK);
    }

    @PostMapping("/{collectionId}/images/{imageId}")
    public ResponseEntity<String> addImage(
            @PathVariable Long collectionId,
            @PathVariable Long imageId,
            @AuthenticationPrincipal User user) {
        return new ResponseEntity<>(collectionService.addImageToCollection(collectionId, imageId, user), HttpStatus.OK);
    }

    @GetMapping("/{id}/images")
    public ResponseEntity<List<?>> getImages(
            @PathVariable Long id,
            @AuthenticationPrincipal User user) {
        return new ResponseEntity<>(collectionService.getImagesByCollection(id, user), HttpStatus.OK);
    }

    @DeleteMapping("/{collectionId}/images/{imageId}")
    public ResponseEntity<String> removeImage(
            @PathVariable Long imageId,
            @AuthenticationPrincipal User user) {
        return new ResponseEntity<>(collectionService.removeImage(imageId, user), HttpStatus.OK);
    }

    @PostMapping("/{collectionId}/videos/{videoId}")
    public ResponseEntity<String> addVideo(
            @PathVariable Long collectionId,
            @PathVariable Long videoId,
            @AuthenticationPrincipal User user) {
        return new ResponseEntity<>(collectionService.addVideoToCollection(collectionId, videoId, user), HttpStatus.OK);
    }

    @GetMapping("/{id}/videos")
    public ResponseEntity<List<?>> getVideos(
            @PathVariable Long id,
            @AuthenticationPrincipal User user) {
        return new ResponseEntity<>(collectionService.getVideosByCollection(id, user), HttpStatus.OK);
    }

    @DeleteMapping("/{collectionId}/videos/{videoId}")
    public ResponseEntity<String> removeVideo(
            @PathVariable Long videoId,
            @AuthenticationPrincipal User user) {
        return new ResponseEntity<>(collectionService.removeVideo(videoId, user), HttpStatus.OK);
    }
}
