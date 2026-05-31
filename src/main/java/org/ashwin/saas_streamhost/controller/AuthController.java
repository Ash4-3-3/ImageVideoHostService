package org.ashwin.saas_streamhost.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.dto.AuthRequest;
import org.ashwin.saas_streamhost.dto.AuthResponse;
import org.ashwin.saas_streamhost.model.ApiKey;
import org.ashwin.saas_streamhost.model.User;
import org.ashwin.saas_streamhost.service.AuthService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    public ResponseEntity<User> register(@Valid @RequestBody AuthRequest request) {
        User user = authService.register(request);
        return new ResponseEntity<>(user, HttpStatus.CREATED);
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody AuthRequest request) {
        AuthResponse response = authService.login(request);
        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    @PostMapping("/api-keys")
    public ResponseEntity<ApiKey> generateApiKey(
            @AuthenticationPrincipal User user,
            @RequestBody Map<String, String> body) {
        String keyName = body.getOrDefault("name", "Default Key");
        ApiKey apiKey = authService.generateApiKey(user, keyName);
        return new ResponseEntity<>(apiKey, HttpStatus.CREATED);
    }

    @GetMapping("/api-keys")
    public ResponseEntity<List<ApiKey>> getApiKeys(@AuthenticationPrincipal User user) {
        return new ResponseEntity<>(authService.getApiKeys(user), HttpStatus.OK);
    }

    @DeleteMapping("/api-keys/{id}")
    public ResponseEntity<String> revokeApiKey(
            @AuthenticationPrincipal User user,
            @PathVariable Long id) {
        authService.revokeApiKey(id, user);
        return new ResponseEntity<>("API key revoked", HttpStatus.OK);
    }
}
