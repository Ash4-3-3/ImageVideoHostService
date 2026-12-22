package org.ashwin.saas_streamhost;

import org.ashwin.saas_streamhost.Repository.*;
import org.ashwin.saas_streamhost.model.OrgRole;
import org.ashwin.saas_streamhost.model.Plan;
import org.ashwin.saas_streamhost.model.TranscodeJob;
import org.ashwin.saas_streamhost.model.User;
import org.ashwin.saas_streamhost.model.Visibility;
import org.ashwin.saas_streamhost.service.TranscodeWorker;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class Phase1FeaturesIntegrationTest {

    @TempDir
    static Path tempStorageDir;

    @DynamicPropertySource
    static void storageProps(DynamicPropertyRegistry registry) {
        registry.add("storage.type", () -> "local");
        registry.add("storage.local-dir", () -> tempStorageDir.toAbsolutePath().toString());
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepo userRepo;
    @Autowired private VideoRepo videoRepo;
    @Autowired private ImageRepo imageRepo;
    @Autowired private CollectionRepo collectionRepo;
    @Autowired private TranscodeJobRepo transcodeJobRepo;
    @Autowired private OrganizationRepo organizationRepo;
    @Autowired private OrganizationMemberRepo organizationMemberRepo;
    @Autowired private OrganizationInviteRepo organizationInviteRepo;

    @MockitoBean
    private TranscodeWorker transcodeWorker;

    private String registerAndLogin(String prefix) throws Exception {
        String email = prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        String password = "testpassword123";
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", password,
                                "name", prefix))))
                .andExpect(status().isCreated());

        MvcResult loginRes = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(loginRes.getResponse().getContentAsString()).get("token").asText();
    }

    private byte[] createSamplePngBytes() throws Exception {
        BufferedImage img = new BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(img, "png", baos);
        return baos.toByteArray();
    }

    @Test
    void testRangeStreamingVisibilityAndEmbeds() throws Exception {
        String ownerToken = registerAndLogin("range-owner");

        byte[] videoBytes = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile file = new MockMultipartFile("videoFile", "sample.mp4", "video/mp4", videoBytes);

        MvcResult uploadRes = mockMvc.perform(multipart("/api/video/upload")
                        .file(file)
                        .param("title", "Range Test Video")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.visibility").value("UNLISTED"))
                .andReturn();
        long videoId = objectMapper.readTree(uploadRes.getResponse().getContentAsString()).get("id").asLong();

        try {
            // Full stream returns 200 with Accept-Ranges: bytes
            mockMvc.perform(get("/api/video/stream/" + videoId))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Accept-Ranges", "bytes"))
                    .andExpect(content().bytes(videoBytes));

            // Range stream returns 206 Partial Content with exact slice
            byte[] expectedSlice = Arrays.copyOfRange(videoBytes, 5, 15);
            mockMvc.perform(get("/api/video/stream/" + videoId)
                            .header("Range", "bytes=5-14"))
                    .andExpect(status().isPartialContent())
                    .andExpect(header().string("Accept-Ranges", "bytes"))
                    .andExpect(header().string("Content-Range", "bytes 5-14/" + videoBytes.length))
                    .andExpect(content().bytes(expectedSlice));

            // Invalid range returns 416
            mockMvc.perform(get("/api/video/stream/" + videoId)
                            .header("Range", "bytes=9999-10010"))
                    .andExpect(status().isRequestedRangeNotSatisfiable());

            // Default UNLISTED video embed succeeds with wildcard CSP frame-ancestors
            mockMvc.perform(get("/api/embed/video/" + videoId))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Security-Policy", "frame-ancestors *"))
                    .andExpect(jsonPath("$.visibility").value("UNLISTED"));

            // Set PRIVATE -> anonymous blocked (403), owner allowed (200)
            mockMvc.perform(put("/api/video/" + videoId + "/settings")
                            .header("Authorization", "Bearer " + ownerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "visibility", Visibility.PRIVATE.name(),
                                    "allowedEmbedDomains", ""))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.visibility").value("PRIVATE"));

            mockMvc.perform(get("/api/embed/video/" + videoId))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/video/stream/" + videoId))
                    .andExpect(status().isForbidden());

            mockMvc.perform(get("/api/embed/video/" + videoId)
                            .header("Authorization", "Bearer " + ownerToken))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Security-Policy", "frame-ancestors 'self'"));

            // Set UNLISTED + domain allowlist -> CSP emits frame-ancestors 'self' + domains
            mockMvc.perform(put("/api/video/" + videoId + "/settings")
                            .header("Authorization", "Bearer " + ownerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "visibility", Visibility.UNLISTED.name(),
                                    "allowedEmbedDomains", "https://app.example.com, *.mysite.io"))))
                    .andExpect(status().isOk());

            mockMvc.perform(get("/api/embed/video/" + videoId))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Security-Policy",
                            "frame-ancestors 'self' https://app.example.com *.mysite.io"));
        } finally {
            cleanupVideosByIds(videoId);
        }
    }

    @Test
    void testOrganizationsRbacInvitesAndOwnerAutoTranscodeQuota() throws Exception {
        String ownerToken = registerAndLogin("org-owner");
        String editorToken = registerAndLogin("org-editor");
        String viewerEmailPrefix = "org-viewer-" + UUID.randomUUID();
        String viewerEmail = viewerEmailPrefix + "@example.com";
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", viewerEmail,
                                "password", "testpassword123",
                                "name", "Viewer User"))))
                .andExpect(status().isCreated());
        String viewerToken = objectMapper.readTree(
                mockMvc.perform(post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(Map.of(
                                        "email", viewerEmail,
                                        "password", "testpassword123"))))
                        .andExpect(status().isOk())
                        .andReturn().getResponse().getContentAsString()).get("token").asText();

        // Upgrade org owner to PRO so autoTranscodeOnUpload = true
        mockMvc.perform(put("/api/plans/upgrade")
                        .param("plan", Plan.PRO.name())
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk());

        // Owner creates organization
        MvcResult orgRes = mockMvc.perform(post("/api/orgs")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Studio One " + UUID.randomUUID(),
                                "allowedEmbedDomains", "https://studio.example.com"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myRole").value("OWNER"))
                .andExpect(jsonPath("$.ownerPlan").value("PRO"))
                .andReturn();
        long orgId = objectMapper.readTree(orgRes.getResponse().getContentAsString()).get("id").asLong();

        Long uploadedVideoId = null;
        try {
            // Create invite link for EDITOR, editor accepts it
            MvcResult invRes = mockMvc.perform(post("/api/orgs/" + orgId + "/invites")
                            .header("Authorization", "Bearer " + ownerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("role", OrgRole.EDITOR.name()))))
                    .andExpect(status().isOk())
                    .andReturn();
            String inviteToken = objectMapper.readTree(invRes.getResponse().getContentAsString()).get("token").asText();

            mockMvc.perform(post("/api/orgs/invites/" + inviteToken + "/accept")
                            .header("Authorization", "Bearer " + editorToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.myRole").value("EDITOR"));

            // Non-member viewer blocked (403)
            mockMvc.perform(get("/api/video/all")
                            .header("Authorization", "Bearer " + viewerToken)
                            .header("X-Organization-Id", orgId))
                    .andExpect(status().isForbidden());

            // Add viewer by email with VIEWER role
            mockMvc.perform(post("/api/orgs/" + orgId + "/members")
                            .header("Authorization", "Bearer " + ownerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "email", viewerEmail,
                                    "role", OrgRole.VIEWER.name()))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.role").value("VIEWER"));

            // VIEWER cannot upload (403)
            MockMultipartFile blockedImg = new MockMultipartFile("imageFile", "x.png", "image/png", createSamplePngBytes());
            mockMvc.perform(multipart("/api/image/upload")
                            .file(blockedImg)
                            .header("Authorization", "Bearer " + viewerToken)
                            .header("X-Organization-Id", orgId))
                    .andExpect(status().isForbidden());

            // EDITOR uploads video into Org -> inherits PRO owner's autoTranscodeOnUpload!
            MockMultipartFile vidFile = new MockMultipartFile("videoFile", "org-clip.mp4", "video/mp4",
                    "fake-mp4-content-for-org".getBytes(StandardCharsets.UTF_8));
            MvcResult vidRes = mockMvc.perform(multipart("/api/video/upload")
                            .file(vidFile)
                            .param("title", "Org Auto-Transcode Clip")
                            .header("Authorization", "Bearer " + editorToken)
                            .header("X-Organization-Id", orgId))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.organizationId").value(orgId))
                    .andExpect(jsonPath("$.transcodeStatus").value("QUEUED"))
                    .andReturn();
            uploadedVideoId = objectMapper.readTree(vidRes.getResponse().getContentAsString()).get("id").asLong();

            // Verify VIEWER can list org videos (200) and cannot delete (403)
            mockMvc.perform(get("/api/video/all")
                            .header("Authorization", "Bearer " + viewerToken)
                            .header("X-Organization-Id", orgId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].id").value(uploadedVideoId));

            mockMvc.perform(delete("/api/video/" + uploadedVideoId)
                            .header("Authorization", "Bearer " + viewerToken))
                    .andExpect(status().isForbidden());

            // Inherited Org CSP domains apply to video embed
            mockMvc.perform(get("/api/embed/video/" + uploadedVideoId))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Security-Policy", "frame-ancestors 'self' https://studio.example.com"));
        } finally {
            if (uploadedVideoId != null) {
                cleanupVideosByIds(uploadedVideoId);
            }
            organizationInviteRepo.deleteAll(organizationInviteRepo.findByOrganizationIdOrderByCreatedAtDesc(orgId));
            organizationMemberRepo.deleteAll(organizationMemberRepo.findByOrganizationIdOrderByCreatedAtAsc(orgId));
            organizationRepo.findById(orgId).ifPresent(organizationRepo::delete);
        }
    }

    @Test
    void testApiKeyLimitAndShareableCollections() throws Exception {
        String token = registerAndLogin("apikey-share");

        // FREE plan allows 2 active API keys
        mockMvc.perform(post("/api/auth/api-keys")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Key 1"))))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/auth/api-keys")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Key 2"))))
                .andExpect(status().isCreated());
        // 3rd API key rejected (429 Too Many Requests / QuotaExceededException)
        mockMvc.perform(post("/api/auth/api-keys")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Key 3"))))
                .andExpect(status().isTooManyRequests());

        // Create collection + 1 UNLISTED image + 1 PRIVATE image
        MvcResult colRes = mockMvc.perform(post("/collection/create")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Shared Portfolio"))))
                .andExpect(status().isCreated())
                .andReturn();
        long colId = objectMapper.readTree(colRes.getResponse().getContentAsString()).get("id").asLong();

        MockMultipartFile png1 = new MockMultipartFile("imageFile", "public-shot.png", "image/png", createSamplePngBytes());
        long imgPublicId = objectMapper.readTree(
                mockMvc.perform(multipart("/api/image/upload").file(png1).header("Authorization", "Bearer " + token))
                        .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();

        MockMultipartFile png2 = new MockMultipartFile("imageFile", "secret-shot.png", "image/png", createSamplePngBytes());
        long imgPrivateId = objectMapper.readTree(
                mockMvc.perform(multipart("/api/image/upload").file(png2).header("Authorization", "Bearer " + token))
                        .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(put("/api/image/" + imgPrivateId + "/settings")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("visibility", "PRIVATE"))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/collection/" + colId + "/images/" + imgPublicId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(post("/collection/" + colId + "/images/" + imgPrivateId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // Search images by name returns matching image only
        mockMvc.perform(get("/api/image/search")
                        .param("q", "public-shot")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(imgPublicId));

        // Enable shareable collection link
        MvcResult shareRes = mockMvc.perform(put("/collection/" + colId + "/share")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("isPublic", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isPublic").value(true))
                .andReturn();
        String shareToken = objectMapper.readTree(shareRes.getResponse().getContentAsString()).get("shareToken").asText();
        assertThat(shareToken).isNotBlank();

        // Anonymous GET /api/public/collections/{token} omits PRIVATE image and exposes UNLISTED image
        MvcResult publicColRes = mockMvc.perform(get("/api/public/collections/" + shareToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Shared Portfolio"))
                .andExpect(jsonPath("$.images.length()").value(1))
                .andReturn();
        JsonNode publicImages = objectMapper.readTree(publicColRes.getResponse().getContentAsString()).get("images");
        assertThat(publicImages.get(0).get("id").asLong()).isEqualTo(imgPublicId);

        // Cleanup
        mockMvc.perform(delete("/api/image/delete/" + imgPublicId).header("Authorization", "Bearer " + token));
        mockMvc.perform(delete("/api/image/delete/" + imgPrivateId).header("Authorization", "Bearer " + token));
        collectionRepo.findById(colId).ifPresent(collectionRepo::delete);
    }

    @Test
    void testArgon2EncodingAndLegacyBcryptMigration() throws Exception {
        String email = "argon2-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        String password = "strongPassword!123";

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", password,
                                "name", "Argon2 Tester"))))
                .andExpect(status().isCreated());

        try {
            User registered = userRepo.findByEmail(email).orElseThrow();
            assertThat(registered.getPassword()).startsWith("{argon2}$argon2id$");

            // Simulate a legacy user whose password was stored with unprefixed BCrypt
            registered.setPassword(new BCryptPasswordEncoder().encode(password));
            userRepo.save(registered);

            // Legacy BCrypt login still succeeds and upgrades hash to {argon2}
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "email", email,
                                    "password", password))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.token").isNotEmpty());

            User upgraded = userRepo.findByEmail(email).orElseThrow();
            assertThat(upgraded.getPassword()).startsWith("{argon2}$argon2id$");

            // Subsequent login using the upgraded Argon2 hash also succeeds
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "email", email,
                                    "password", password))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.token").isNotEmpty());
        } finally {
            userRepo.findByEmail(email).ifPresent(userRepo::delete);
        }
    }

    private void cleanupVideosByIds(long... ids) {
        for (long id : ids) {
            for (TranscodeJob job : transcodeJobRepo.findAll()) {
                if (job.getVideoId() != null && job.getVideoId().equals(id)) {
                    transcodeJobRepo.delete(job);
                }
            }
            videoRepo.findById(id).ifPresent(videoRepo::delete);
        }
    }
}
