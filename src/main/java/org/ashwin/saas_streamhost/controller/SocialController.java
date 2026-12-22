package org.ashwin.saas_streamhost.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.dto.*;
import org.ashwin.saas_streamhost.model.SocialPlatform;
import org.ashwin.saas_streamhost.model.User;
import org.ashwin.saas_streamhost.service.SocialOAuthService;
import org.ashwin.saas_streamhost.service.SocialPublishService;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/social")
@RequiredArgsConstructor
public class SocialController {

    private final SocialOAuthService oauthService;
    private final SocialPublishService publishService;

    @GetMapping("/config")
    public ResponseEntity<Map<String, Object>> getConfig() {
        return ResponseEntity.ok(oauthService.getConfig());
    }

    @GetMapping("/accounts")
    public ResponseEntity<List<SocialAccountResponse>> listAccounts(
            @AuthenticationPrincipal User user,
            @RequestHeader(value = "X-Organization-Id", required = false) Long orgId) {
        return ResponseEntity.ok(oauthService.listAccounts(user, orgId));
    }

    @PostMapping("/connect/{platform}")
    public ResponseEntity<SocialConnectResponse> connectPlatform(
            @PathVariable String platform,
            @RequestBody(required = false) Map<String, Object> body,
            @RequestHeader(value = "X-Organization-Id", required = false) Long orgId,
            @AuthenticationPrincipal User user) {
        SocialPlatform resolved = SocialPlatform.valueOf(platform.toUpperCase());
        Boolean sandbox = body != null && body.get("sandbox") instanceof Boolean b ? b : null;
        String handle = body != null && body.get("handle") instanceof String s ? s : null;
        return ResponseEntity.ok(oauthService.startConnect(user, orgId, resolved, sandbox, handle));
    }

    @GetMapping("/callback/{platform}")
    public ResponseEntity<Void> oauthCallback(
            @PathVariable String platform,
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String state) {
        SocialPlatform resolved = SocialPlatform.valueOf(platform.toUpperCase());
        String redirectUrl = oauthService.handleCallback(resolved, code, state);
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(redirectUrl))
                .build();
    }

    @DeleteMapping("/accounts/{id}")
    public ResponseEntity<Map<String, String>> disconnectAccount(
            @PathVariable Long id,
            @RequestHeader(value = "X-Organization-Id", required = false) Long orgId,
            @AuthenticationPrincipal User user) {
        oauthService.disconnectAccount(user, orgId, id);
        return ResponseEntity.ok(Map.of("message", "Social account disconnected"));
    }

    @PostMapping("/publish")
    public ResponseEntity<SocialPostResponse> publish(
            @Valid @RequestBody SocialPublishRequest request,
            @RequestHeader(value = "X-Organization-Id", required = false) Long orgId,
            @AuthenticationPrincipal User user) {
        SocialPostResponse response = publishService.submitPublish(user, orgId, request);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
    }

    @GetMapping("/posts")
    public ResponseEntity<PagedResponse<SocialPostResponse>> listPosts(
            @AuthenticationPrincipal User user,
            @RequestHeader(value = "X-Organization-Id", required = false) Long orgId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var result = publishService.listPosts(user, orgId, PageRequest.of(page, size));
        return ResponseEntity.ok(PagedResponse.from(result, java.util.function.Function.identity()));
    }

    @PostMapping("/posts/{postId}/targets/{targetId}/retry")
    public ResponseEntity<SocialPostResponse> retryTarget(
            @PathVariable Long postId,
            @PathVariable Long targetId,
            @RequestHeader(value = "X-Organization-Id", required = false) Long orgId,
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(publishService.retryTarget(user, orgId, postId, targetId));
    }
}
