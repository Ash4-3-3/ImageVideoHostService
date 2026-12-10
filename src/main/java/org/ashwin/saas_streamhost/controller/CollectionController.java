package org.ashwin.saas_streamhost.controller;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.dto.CollectionResponse;
import org.ashwin.saas_streamhost.dto.ImageResponse;
import org.ashwin.saas_streamhost.dto.VideoResponse;
import org.ashwin.saas_streamhost.model.Collection;
import org.ashwin.saas_streamhost.model.Image;
import org.ashwin.saas_streamhost.model.OrgRole;
import org.ashwin.saas_streamhost.model.Organization;
import org.ashwin.saas_streamhost.model.User;
import org.ashwin.saas_streamhost.model.Video;
import org.ashwin.saas_streamhost.service.CollectionService;
import org.ashwin.saas_streamhost.service.OrganizationService;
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
    private final OrganizationService organizationService;

    public record ShareRequest(boolean isPublic) {}

    @PostMapping("/create")
    public ResponseEntity<CollectionResponse> createCollection(
            @RequestBody Collection collection,
            @RequestHeader(value = "X-Organization-Id", required = false) Long orgId,
            @AuthenticationPrincipal User user) {
        Organization org = organizationService.resolveWorkspace(user, orgId, OrgRole.EDITOR);
        User quotaOwner = organizationService.resolveQuotaOwner(user, org);
        planService.checkCollectionQuota(quotaOwner);
        Collection created = collectionService.createCollection(collection, user, orgId);
        return new ResponseEntity<>(CollectionResponse.from(created), HttpStatus.CREATED);
    }

    @GetMapping("/all")
    public ResponseEntity<List<CollectionResponse>> getAllCollections(
            @RequestHeader(value = "X-Organization-Id", required = false) Long orgId,
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(
                collectionService.getAllCollections(user, orgId).stream()
                        .map(CollectionResponse::from).toList());
    }

    @PutMapping("/{id}/share")
    public ResponseEntity<CollectionResponse> toggleShare(
            @PathVariable Long id,
            @RequestBody ShareRequest request,
            @AuthenticationPrincipal User user) {
        Collection updated = collectionService.toggleShare(id, request.isPublic(), user);
        return ResponseEntity.ok(CollectionResponse.from(updated));
    }

    @GetMapping("/{id}")
    public ResponseEntity<CollectionResponse> getCollection(
            @PathVariable Long id,
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(CollectionResponse.from(collectionService.getCollection(id, user)));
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
