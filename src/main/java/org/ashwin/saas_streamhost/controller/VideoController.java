package org.ashwin.saas_streamhost.controller;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.model.User;
import org.ashwin.saas_streamhost.model.Video;
import org.ashwin.saas_streamhost.service.VideoService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/video")
@RequiredArgsConstructor
public class VideoController {

    private final VideoService videoService;

    @PostMapping("/upload")
    public ResponseEntity<Video> uploadVideo(
            @RequestParam("videoFile") MultipartFile videoFile,
            @RequestParam(value = "title", required = false) String title,
            @RequestParam(value = "description", required = false) String description,
            @AuthenticationPrincipal User user) throws IOException {
        Video saved = videoService.uploadVideo(
                title != null ? title : videoFile.getOriginalFilename(),
                description,
                videoFile,
                user);
        return new ResponseEntity<>(saved, HttpStatus.CREATED);
    }

    @GetMapping("/all")
    public ResponseEntity<List<Video>> getAllVideos(@AuthenticationPrincipal User user) {
        return new ResponseEntity<>(videoService.getAllVideos(user), HttpStatus.OK);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Video> getVideo(@PathVariable Long id) {
        Video video = videoService.getVideo(id);
        return new ResponseEntity<>(video, HttpStatus.OK);
    }

    @GetMapping("/stream/{id}")
    public ResponseEntity<byte[]> streamVideo(@PathVariable Long id) {
        Video video = videoService.getVideo(id);
        byte[] data = videoService.getVideoFile(id);
        String contentType = video.getContentType() != null ? video.getContentType() : "video/mp4";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, contentType)
                .header(HttpHeaders.CACHE_CONTROL, "public, max-age=31536000")
                .body(data);
    }

    @GetMapping("/search")
    public ResponseEntity<List<Video>> searchVideos(@RequestParam("q") String keyword) {
        return new ResponseEntity<>(videoService.searchVideos(keyword), HttpStatus.OK);
    }

    @GetMapping("/collection/{collectionId}")
    public ResponseEntity<List<Video>> getVideosByCollection(@PathVariable Long collectionId) {
        return new ResponseEntity<>(videoService.getVideosByCollection(collectionId), HttpStatus.OK);
    }

    @PutMapping("/{id}/metadata")
    public ResponseEntity<Video> updateMetadata(
            @PathVariable Long id,
            @RequestParam(value = "title", required = false) String title,
            @RequestParam(value = "description", required = false) String description,
            @AuthenticationPrincipal User user) {
        Video updated = videoService.updateVideoMetadata(id, title, description, user);
        return new ResponseEntity<>(updated, HttpStatus.OK);
    }

    @PutMapping("/{id}/file")
    public ResponseEntity<Video> replaceFile(
            @PathVariable Long id,
            @RequestParam("videoFile") MultipartFile videoFile,
            @AuthenticationPrincipal User user) throws IOException {
        Video updated = videoService.replaceVideoFile(id, videoFile, user);
        return new ResponseEntity<>(updated, HttpStatus.OK);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<String> deleteVideo(
            @PathVariable Long id,
            @AuthenticationPrincipal User user) {
        videoService.deleteVideo(id, user);
        return new ResponseEntity<>("Deleted", HttpStatus.OK);
    }
}
