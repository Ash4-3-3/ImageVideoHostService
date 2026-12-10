package org.ashwin.saas_streamhost.controller;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.dto.EmbedVideoResponse;
import org.ashwin.saas_streamhost.dto.SharedCollectionResponse;
import org.ashwin.saas_streamhost.model.User;
import org.ashwin.saas_streamhost.model.Video;
import org.ashwin.saas_streamhost.service.CollectionService;
import org.ashwin.saas_streamhost.service.OrganizationService;
import org.ashwin.saas_streamhost.service.VideoService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class PublicEmbedController {

    private final VideoService videoService;
    private final CollectionService collectionService;
    private final OrganizationService organizationService;

    @GetMapping("/embed/video/{id}")
    public ResponseEntity<EmbedVideoResponse> getEmbedVideo(
            @PathVariable Long id,
            @AuthenticationPrincipal User viewer) {
        Video video = videoService.getVideo(id);
        videoService.checkReadAccess(video, viewer);
        String effectiveDomains = organizationService.resolveEffectiveEmbedDomains(
                video.getAllowedEmbedDomains(), video.getOrganization());
        String frameAncestors = organizationService.buildFrameAncestorsCsp(
                video.getVisibility(), video.getAllowedEmbedDomains(), video.getOrganization());
        return ResponseEntity.ok()
                .header("Content-Security-Policy", frameAncestors)
                .body(EmbedVideoResponse.from(video, effectiveDomains));
    }

    @GetMapping("/public/collections/{shareToken}")
    public ResponseEntity<SharedCollectionResponse> getSharedCollection(@PathVariable String shareToken) {
        return ResponseEntity.ok(collectionService.getSharedCollection(shareToken));
    }
}
