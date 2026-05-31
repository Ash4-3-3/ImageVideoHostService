package org.ashwin.saas_streamhost.controller;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.model.Image;
import org.ashwin.saas_streamhost.model.User;
import org.ashwin.saas_streamhost.service.ImageService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/image")
@RequiredArgsConstructor
public class ImageController {

    private final ImageService imageService;

    @GetMapping("/images")
    public ResponseEntity<List<Image>> getImages(@AuthenticationPrincipal User user) {
        return new ResponseEntity<>(imageService.getAllImages(user), HttpStatus.OK);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Image> getImage(@PathVariable Long id) {
        Image image = imageService.getImage(id);
        return new ResponseEntity<>(image, HttpStatus.OK);
    }

    @GetMapping("/view/{id}")
    public ResponseEntity<byte[]> viewImage(@PathVariable Long id) {
        Image image = imageService.getImage(id);
        byte[] data = imageService.getImageFile(id);
        String contentType = image.getContentType() != null ? image.getContentType() : "image/jpeg";
        return ResponseEntity.ok()
                .header("Cache-Control", "public, max-age=31536000")
                .header("Content-Type", contentType)
                .body(data);
    }

    @PostMapping(path = "/upload")
    public ResponseEntity<Image> uploadImage(
            @RequestParam("imageFile") MultipartFile imageFile,
            @AuthenticationPrincipal User user) throws IOException {
        Image uploadedImage = imageService.uploadImage(imageFile, user);
        return new ResponseEntity<>(uploadedImage, HttpStatus.CREATED);
    }

    @PutMapping("/update/{id}")
    public ResponseEntity<Image> updateImage(
            @PathVariable Long id,
            @RequestPart MultipartFile imageFile,
            @AuthenticationPrincipal User user) throws IOException {
        Image updated = imageService.updateImage(id, imageFile, user);
        return new ResponseEntity<>(updated, HttpStatus.OK);
    }

    @DeleteMapping("/delete/{id}")
    public ResponseEntity<String> deleteImage(
            @PathVariable Long id,
            @AuthenticationPrincipal User user) {
        imageService.deleteImage(id, user);
        return new ResponseEntity<>("Deleted", HttpStatus.OK);
    }
}
