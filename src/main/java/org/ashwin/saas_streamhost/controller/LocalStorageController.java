package org.ashwin.saas_streamhost.controller;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.service.LocalStorageService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Serves signed pre-signed URLs when running with local filesystem storage.
 */
@RestController
@RequestMapping("/api/storage")
@RequiredArgsConstructor
@ConditionalOnProperty(name = "storage.type", havingValue = "local", matchIfMissing = true)
public class LocalStorageController {

    private final LocalStorageService localStorageService;

    @GetMapping("/objects")
    public ResponseEntity<byte[]> getSignedObject(
            @RequestParam("key") String key,
            @RequestParam("expires") long expires,
            @RequestParam("sig") String sig) {
        if (!localStorageService.isValidSignature(key, expires, sig)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        byte[] data = localStorageService.download(key);
        String contentType = localStorageService.detectContentType(key);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, contentType)
                .header(HttpHeaders.CACHE_CONTROL, "public, max-age=3600")
                .body(data);
    }
}
