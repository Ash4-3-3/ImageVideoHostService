package org.ashwin.saas_streamhost.service;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.Repository.SocialAccountRepo;
import org.ashwin.saas_streamhost.Repository.UserRepo;
import org.ashwin.saas_streamhost.dto.SocialAccountResponse;
import org.ashwin.saas_streamhost.dto.SocialConnectResponse;
import org.ashwin.saas_streamhost.exception.ResourceNotFoundException;
import org.ashwin.saas_streamhost.model.OrgRole;
import org.ashwin.saas_streamhost.model.Organization;
import org.ashwin.saas_streamhost.model.SocialAccount;
import org.ashwin.saas_streamhost.model.SocialPlatform;
import org.ashwin.saas_streamhost.model.User;
import org.ashwin.saas_streamhost.service.social.SocialPublisherSupport;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class SocialOAuthService {

    private final SocialAccountRepo accountRepo;
    private final UserRepo userRepo;
    private final OrganizationService organizationService;
    private final TokenEncryptionService encryptionService;
    private final SocialPublisherSupport httpSupport;

    @Value("${social.mock-mode:true}")
    private boolean mockMode;

    @Value("${social.encryption-secret}")
    private String stateSecret;

    @Value("${social.oauth.redirect-base:http://localhost:8080/api/social/callback}")
    private String redirectBase;

    @Value("${social.frontend-redirect:http://localhost:3000/social}")
    private String frontendRedirect;

    @Value("${social.youtube.client-id:}")
    private String youtubeClientId;
    @Value("${social.youtube.client-secret:}")
    private String youtubeClientSecret;

    @Value("${social.instagram.client-id:}")
    private String instagramClientId;
    @Value("${social.instagram.client-secret:}")
    private String instagramClientSecret;

    @Value("${social.tiktok.client-key:}")
    private String tiktokClientKey;
    @Value("${social.tiktok.client-secret:}")
    private String tiktokClientSecret;

    @Value("${social.x.client-id:}")
    private String xClientId;
    @Value("${social.x.client-secret:}")
    private String xClientSecret;

    public Map<String, Object> getConfig() {
        Map<String, Boolean> configured = new LinkedHashMap<>();
        for (SocialPlatform p : SocialPlatform.values()) {
            configured.put(p.name(), isPlatformConfigured(p));
        }
        return Map.of(
                "mockMode", mockMode,
                "configuredPlatforms", configured
        );
    }

    @Transactional(readOnly = true)
    public List<SocialAccountResponse> listAccounts(User user, Long orgId) {
        Organization org = organizationService.resolveWorkspace(user, orgId, OrgRole.VIEWER);
        List<SocialAccount> accounts = (org != null)
                ? accountRepo.findByOrganizationIdAndActiveTrueOrderByCreatedAtDesc(org.getId())
                : accountRepo.findByUserIdAndOrganizationIsNullAndActiveTrueOrderByCreatedAtDesc(user.getId());
        return accounts.stream().map(SocialAccountResponse::from).toList();
    }

    @Transactional
    public SocialConnectResponse startConnect(User user, Long orgId, SocialPlatform platform,
                                              Boolean sandboxRequested, String customHandle) {
        Organization org = organizationService.resolveWorkspace(user, orgId, OrgRole.EDITOR);
        boolean useSandbox = Boolean.TRUE.equals(sandboxRequested)
                || (mockMode && !isPlatformConfigured(platform));

        if (useSandbox) {
            SocialAccount saved = upsertSandboxAccount(user, org, platform, customHandle);
            return new SocialConnectResponse(true, null, SocialAccountResponse.from(saved));
        }

        if (!isPlatformConfigured(platform)) {
            throw new IllegalArgumentException(
                    "OAuth credentials are not configured for " + platform + ". Set credentials or enable sandbox mode.");
        }

        String state = signState(user.getId(), org != null ? org.getId() : null, platform);
        String authUrl = buildAuthorizationUrl(platform, state);
        return new SocialConnectResponse(false, authUrl, null);
    }

    @Transactional
    public String handleCallback(SocialPlatform platform, String code, String state) {
        if (code == null || code.isBlank()) {
            return frontendRedirect + "?error=" + encode("Missing authorization code from " + platform);
        }

        StatePayload parsed = verifyState(state, platform);
        User user = userRepo.findById(parsed.userId())
                .orElseThrow(() -> new ResourceNotFoundException("User", parsed.userId()));
        Organization org = parsed.orgId() != null
                ? organizationService.resolveWorkspace(user, parsed.orgId(), OrgRole.EDITOR)
                : null;

        OAuthTokenResult tokenResult = exchangeCode(platform, code);
        SocialProfile profile = fetchProfile(platform, tokenResult.accessToken());

        SocialAccount account = findExisting(user.getId(), org != null ? org.getId() : null,
                platform, profile.externalId()).orElseGet(SocialAccount::new);
        account.setUser(user);
        account.setOrganization(org);
        account.setPlatform(platform);
        account.setExternalAccountId(profile.externalId());
        account.setAccountHandle(profile.handle());
        account.setDisplayName(profile.displayName());
        account.setEncryptedAccessToken(encryptionService.encrypt(tokenResult.accessToken()));
        if (tokenResult.refreshToken() != null) {
            account.setEncryptedRefreshToken(encryptionService.encrypt(tokenResult.refreshToken()));
        }
        account.setTokenExpiresAt(tokenResult.expiresInSeconds() > 0
                ? LocalDateTime.now().plusSeconds(tokenResult.expiresInSeconds())
                : null);
        account.setSandbox(false);
        account.setActive(true);
        accountRepo.save(account);

        return frontendRedirect + "?connected=" + platform.name();
    }

    @Transactional
    public void disconnectAccount(User user, Long orgId, Long accountId) {
        Organization org = organizationService.resolveWorkspace(user, orgId, OrgRole.EDITOR);
        SocialAccount account = accountRepo.findById(accountId)
                .orElseThrow(() -> new ResourceNotFoundException("SocialAccount", accountId));

        if (org != null) {
            if (account.getOrganization() == null || !account.getOrganization().getId().equals(org.getId())) {
                throw new ResourceNotFoundException("SocialAccount", accountId);
            }
        } else {
            if (account.getOrganization() != null || !account.getUser().getId().equals(user.getId())) {
                throw new ResourceNotFoundException("SocialAccount", accountId);
            }
        }

        account.setActive(false);
        account.setEncryptedAccessToken(null);
        account.setEncryptedRefreshToken(null);
        accountRepo.save(account);
    }

    private SocialAccount upsertSandboxAccount(User user, Organization org, SocialPlatform platform, String customHandle) {
        String baseName = (customHandle != null && !customHandle.isBlank())
                ? customHandle.trim()
                : (org != null ? org.getSlug() : (user.getName() != null && !user.getName().isBlank() ? user.getName() : "creator"));
        String normalizedHandle = "@" + baseName.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9_]", "")
                .replaceAll("^$", "creator");
        String externalId = "sandbox_" + platform.name().toLowerCase(Locale.ROOT) + "_" + normalizedHandle.substring(1);

        SocialAccount account = findExisting(user.getId(), org != null ? org.getId() : null,
                platform, externalId).orElseGet(SocialAccount::new);
        account.setUser(user);
        account.setOrganization(org);
        account.setPlatform(platform);
        account.setExternalAccountId(externalId);
        account.setAccountHandle(normalizedHandle);
        account.setDisplayName(baseName + " (" + platform.name() + " Sandbox)");
        account.setEncryptedAccessToken(encryptionService.encrypt("sandbox-token-" + UUID.randomUUID()));
        account.setTokenExpiresAt(LocalDateTime.now().plusDays(30));
        account.setSandbox(true);
        account.setActive(true);
        return accountRepo.save(account);
    }

    private Optional<SocialAccount> findExisting(Long userId, Long orgId, SocialPlatform platform, String externalId) {
        if (orgId != null) {
            return accountRepo.findByOrganizationIdAndPlatformAndExternalAccountId(orgId, platform, externalId);
        }
        return accountRepo.findByUserIdAndOrganizationIsNullAndPlatformAndExternalAccountId(userId, platform, externalId);
    }

    private boolean isPlatformConfigured(SocialPlatform platform) {
        return switch (platform) {
            case YOUTUBE -> !youtubeClientId.isBlank() && !youtubeClientSecret.isBlank();
            case INSTAGRAM -> !instagramClientId.isBlank() && !instagramClientSecret.isBlank();
            case TIKTOK -> !tiktokClientKey.isBlank() && !tiktokClientSecret.isBlank();
            case X -> !xClientId.isBlank() && !xClientSecret.isBlank();
        };
    }

    private String buildAuthorizationUrl(SocialPlatform platform, String state) {
        String callback = redirectBase + "/" + platform.name().toLowerCase(Locale.ROOT);
        return switch (platform) {
            case YOUTUBE -> UriComponentsBuilder.fromUriString("https://accounts.google.com/o/oauth2/v2/auth")
                    .queryParam("client_id", youtubeClientId)
                    .queryParam("redirect_uri", callback)
                    .queryParam("response_type", "code")
                    .queryParam("access_type", "offline")
                    .queryParam("prompt", "consent")
                    .queryParam("scope", "https://www.googleapis.com/auth/youtube.upload https://www.googleapis.com/auth/youtube.readonly")
                    .queryParam("state", state)
                    .toUriString();
            case INSTAGRAM -> UriComponentsBuilder.fromUriString("https://www.facebook.com/v21.0/dialog/oauth")
                    .queryParam("client_id", instagramClientId)
                    .queryParam("redirect_uri", callback)
                    .queryParam("scope", "instagram_basic,instagram_content_publish,pages_show_list")
                    .queryParam("response_type", "code")
                    .queryParam("state", state)
                    .toUriString();
            case TIKTOK -> UriComponentsBuilder.fromUriString("https://www.tiktok.com/v2/auth/authorize/")
                    .queryParam("client_key", tiktokClientKey)
                    .queryParam("redirect_uri", callback)
                    .queryParam("response_type", "code")
                    .queryParam("scope", "user.info.basic,video.publish")
                    .queryParam("state", state)
                    .toUriString();
            case X -> UriComponentsBuilder.fromUriString("https://twitter.com/i/oauth2/authorize")
                    .queryParam("client_id", xClientId)
                    .queryParam("redirect_uri", callback)
                    .queryParam("response_type", "code")
                    .queryParam("scope", "tweet.read tweet.write users.read offline.access")
                    .queryParam("state", state)
                    .queryParam("code_challenge", "plain")
                    .queryParam("code_challenge_method", "plain")
                    .toUriString();
        };
    }

    private OAuthTokenResult exchangeCode(SocialPlatform platform, String code) {
        String callback = redirectBase + "/" + platform.name().toLowerCase(Locale.ROOT);
        JsonNode json = switch (platform) {
            case YOUTUBE -> httpSupport.postForm("https://oauth2.googleapis.com/token", Map.of(
                    "code", code,
                    "client_id", youtubeClientId,
                    "client_secret", youtubeClientSecret,
                    "redirect_uri", callback,
                    "grant_type", "authorization_code"
            ));
            case INSTAGRAM -> httpSupport.postForm("https://graph.facebook.com/v21.0/oauth/access_token", Map.of(
                    "code", code,
                    "client_id", instagramClientId,
                    "client_secret", instagramClientSecret,
                    "redirect_uri", callback
            ));
            case TIKTOK -> httpSupport.postForm("https://open.tiktokapis.com/v2/oauth/token/", Map.of(
                    "code", code,
                    "client_key", tiktokClientKey,
                    "client_secret", tiktokClientSecret,
                    "redirect_uri", callback,
                    "grant_type", "authorization_code"
            ));
            case X -> httpSupport.postForm("https://api.twitter.com/2/oauth2/token", Map.of(
                    "code", code,
                    "client_id", xClientId,
                    "redirect_uri", callback,
                    "grant_type", "authorization_code",
                    "code_verifier", "plain"
            ));
        };
        String accessToken = json.path("access_token").asString("");
        if (accessToken.isBlank()) {
            throw new IllegalStateException("OAuth token exchange failed for " + platform);
        }
        String refreshToken = json.path("refresh_token").asString(null);
        long expiresIn = json.path("expires_in").asLong(0);
        return new OAuthTokenResult(accessToken, refreshToken, expiresIn);
    }

    private SocialProfile fetchProfile(SocialPlatform platform, String accessToken) {
        return switch (platform) {
            case YOUTUBE -> {
                JsonNode res = httpSupport.getJson(
                        "https://www.googleapis.com/youtube/v3/channels?part=snippet&mine=true", accessToken);
                JsonNode item = res.path("items").path(0);
                String id = item.path("id").asString(UUID.randomUUID().toString());
                String title = item.path("snippet").path("title").asString("YouTube Channel");
                String customUrl = item.path("snippet").path("customUrl").asString("@" + title.replaceAll("\\s+", "").toLowerCase(Locale.ROOT));
                yield new SocialProfile(id, customUrl, title);
            }
            case INSTAGRAM -> {
                JsonNode res = httpSupport.getJson(
                        "https://graph.facebook.com/v21.0/me?fields=id,name", accessToken);
                String id = res.path("id").asString(UUID.randomUUID().toString());
                String name = res.path("name").asString("Instagram Creator");
                yield new SocialProfile(id, "@" + name.replaceAll("\\s+", "").toLowerCase(Locale.ROOT), name);
            }
            case TIKTOK -> {
                JsonNode res = httpSupport.getJson(
                        "https://open.tiktokapis.com/v2/user/info/?fields=open_id,display_name,username", accessToken);
                JsonNode userNode = res.path("data").path("user");
                String id = userNode.path("open_id").asString(UUID.randomUUID().toString());
                String username = userNode.path("username").asString("tiktokcreator");
                String display = userNode.path("display_name").asString(username);
                yield new SocialProfile(id, "@" + username, display);
            }
            case X -> {
                JsonNode res = httpSupport.getJson("https://api.twitter.com/2/users/me", accessToken);
                JsonNode data = res.path("data");
                String id = data.path("id").asString(UUID.randomUUID().toString());
                String username = data.path("username").asString("xcreator");
                String name = data.path("name").asString(username);
                yield new SocialProfile(id, "@" + username, name);
            }
        };
    }

    private String signState(Long userId, Long orgId, SocialPlatform platform) {
        long exp = Instant.now().plusSeconds(600).getEpochSecond();
        String payload = userId + ":" + (orgId != null ? orgId : "") + ":" + platform.name() + ":" + exp + ":" + UUID.randomUUID();
        String encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        String sig = hmac(encoded);
        return encoded + "." + sig;
    }

    private StatePayload verifyState(String state, SocialPlatform expectedPlatform) {
        if (state == null || !state.contains(".")) {
            throw new IllegalArgumentException("Invalid OAuth state");
        }
        String[] parts = state.split("\\.", 2);
        String expectedSig = hmac(parts[0]);
        if (!MessageDigest.isEqual(expectedSig.getBytes(StandardCharsets.UTF_8), parts[1].getBytes(StandardCharsets.UTF_8))) {
            throw new IllegalArgumentException("Invalid OAuth state signature");
        }
        String decoded = new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8);
        String[] fields = decoded.split(":", 5);
        if (fields.length < 4) {
            throw new IllegalArgumentException("Malformed OAuth state");
        }
        Long userId = Long.parseLong(fields[0]);
        Long orgId = fields[1].isEmpty() ? null : Long.parseLong(fields[1]);
        SocialPlatform platform = SocialPlatform.valueOf(fields[2]);
        long exp = Long.parseLong(fields[3]);
        if (platform != expectedPlatform || Instant.now().getEpochSecond() > exp) {
            throw new IllegalArgumentException("Expired or mismatched OAuth state");
        }
        return new StatePayload(userId, orgId);
    }

    private String hmac(String input) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(stateSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(input.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Failed to sign OAuth state", e);
        }
    }

    private static String encode(String s) {
        return java.net.URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private record OAuthTokenResult(String accessToken, String refreshToken, long expiresInSeconds) {}
    private record SocialProfile(String externalId, String handle, String displayName) {}
    private record StatePayload(Long userId, Long orgId) {}
}
