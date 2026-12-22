package org.ashwin.saas_streamhost;

import org.ashwin.saas_streamhost.Repository.*;
import org.ashwin.saas_streamhost.model.*;
import org.ashwin.saas_streamhost.service.FFmpegService;
import org.ashwin.saas_streamhost.service.SocialPublishService;
import org.ashwin.saas_streamhost.service.SocialPublishWorker;
import org.ashwin.saas_streamhost.service.TokenEncryptionService;
import org.ashwin.saas_streamhost.service.TranscodeWorker;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SocialPhase3IntegrationTest {

    @TempDir
    static Path tempStorageDir;

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("storage.type", () -> "local");
        registry.add("storage.local-dir", () -> tempStorageDir.toAbsolutePath().toString());
        registry.add("social.mock-mode", () -> "true");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TokenEncryptionService encryptionService;

    @Autowired
    private FFmpegService ffmpegService;

    @Autowired
    private SocialPublishService publishService;

    @Autowired
    private SocialPostRepo postRepo;

    @Autowired
    private SocialPostTargetRepo targetRepo;

    @Autowired
    private SocialAccountRepo accountRepo;

    @Autowired
    private OrganizationMemberRepo memberRepo;

    @Autowired
    private OrganizationRepo organizationRepo;

    @Autowired
    private VideoRepo videoRepo;

    @Autowired
    private UsageRecordRepo usageRecordRepo;

    @Autowired
    private UserRepo userRepo;

    @MockitoBean
    private TranscodeWorker transcodeWorker;

    @MockitoBean
    private SocialPublishWorker socialPublishWorker;

    @Test
    void tokenEncryptionRoundTripAndTamperRejection() {
        String raw = "ya29.secret-oauth-token-" + UUID.randomUUID();
        String encrypted = encryptionService.encrypt(raw);
        assertThat(encrypted).isNotBlank().isNotEqualTo(raw);
        assertThat(encryptionService.decrypt(encrypted)).isEqualTo(raw);

        String tampered = encrypted.substring(0, encrypted.length() - 2) + "AA";
        assertThatThrownBy(() -> encryptionService.decrypt(tampered))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void ffmpegVertical9x16Produces1080x1920() throws Exception {
        Path src = Files.createTempFile("src-16x9-", ".mp4");
        Path outBlur = Files.createTempFile("out-9x16-blur-", ".mp4");
        Path outCrop = Files.createTempFile("out-9x16-crop-", ".mp4");
        try {
            generateSampleMp4(src);
            ffmpegService.transcodeVertical9x16(src, outBlur, "blur");
            ffmpegService.transcodeVertical9x16(src, outCrop, "crop");

            FFmpegService.ProbeResult blurProbe = ffmpegService.probe(outBlur);
            assertThat(blurProbe.width()).isEqualTo(1080);
            assertThat(blurProbe.height()).isEqualTo(1920);

            FFmpegService.ProbeResult cropProbe = ffmpegService.probe(outCrop);
            assertThat(cropProbe.width()).isEqualTo(1080);
            assertThat(cropProbe.height()).isEqualTo(1920);
        } finally {
            Files.deleteIfExists(src);
            Files.deleteIfExists(outBlur);
            Files.deleteIfExists(outCrop);
        }
    }

    @Test
    void oneClickMultiPlatformPublishRetryAndOrgRbac() throws Exception {
        String ownerEmail = "social-owner-" + UUID.randomUUID() + "@example.com";
        String viewerEmail = "social-viewer-" + UUID.randomUUID() + "@example.com";
        String password = "testpassword123";

        Long ownerId = null;
        Long viewerId = null;
        Long orgId = null;
        Long videoId = null;
        Long postId = null;
        List<Long> accountIds = List.of();
        Path sampleMp4 = Files.createTempFile("social-sample-", ".mp4");

        try {
            generateSampleMp4(sampleMp4);
            byte[] videoBytes = Files.readAllBytes(sampleMp4);

            ownerId = registerUser(ownerEmail, password, "Creator Owner");
            String ownerToken = loginUser(ownerEmail, password);

            viewerId = registerUser(viewerEmail, password, "Org Viewer");
            String viewerToken = loginUser(viewerEmail, password);

            // Create Org and add viewer
            MvcResult orgRes = mockMvc.perform(post("/api/orgs")
                            .header("Authorization", "Bearer " + ownerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("name", "Creator Team"))))
                    .andExpect(status().isOk())
                    .andReturn();
            orgId = objectMapper.readTree(orgRes.getResponse().getContentAsString()).get("id").asLong();

            mockMvc.perform(post("/api/orgs/" + orgId + "/members")
                            .header("Authorization", "Bearer " + ownerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("email", viewerEmail, "role", "VIEWER"))))
                    .andExpect(status().isOk());

            // Connect all 4 social platforms in sandbox mode inside Org
            Long ytId = connectSandbox(ownerToken, orgId, "YOUTUBE", "myytchannel");
            Long igId = connectSandbox(ownerToken, orgId, "INSTAGRAM", "myig");
            Long ttId = connectSandbox(ownerToken, orgId, "TIKTOK", "mytiktok");
            Long xId = connectSandbox(ownerToken, orgId, "X", "myx");
            accountIds = List.of(ytId, igId, ttId, xId);

            // Upload 1280x720 video to Org
            MockMultipartFile mf = new MockMultipartFile("videoFile", "clip.mp4", "video/mp4", videoBytes);
            MvcResult uploadRes = mockMvc.perform(multipart("/api/video/upload")
                            .file(mf)
                            .param("title", "Creator Launch Clip")
                            .header("Authorization", "Bearer " + ownerToken)
                            .header("X-Organization-Id", orgId))
                    .andExpect(status().isCreated())
                    .andReturn();
            videoId = objectMapper.readTree(uploadRes.getResponse().getContentAsString()).get("id").asLong();

            // VIEWER cannot publish (403 Forbidden)
            String publishPayload = objectMapper.writeValueAsString(Map.of(
                    "mediaType", "VIDEO",
                    "mediaId", videoId,
                    "caption", "New launch reel!",
                    "hashtags", "#launch #streamhost",
                    "verticalFormat9x16", true,
                    "verticalCropMode", "blur",
                    "targets", List.of(
                            Map.of("accountId", ytId, "postFormat", "SHORT"),
                            Map.of("accountId", igId, "postFormat", "REEL"),
                            Map.of("accountId", ttId, "postFormat", "TIKTOK"),
                            Map.of("accountId", xId, "postFormat", "POST", "customCaption", "Watch on X!")
                    )
            ));

            mockMvc.perform(post("/api/social/publish")
                            .header("Authorization", "Bearer " + viewerToken)
                            .header("X-Organization-Id", orgId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(publishPayload))
                    .andExpect(status().isForbidden());

            // OWNER submits 1-click multi-platform publish
            MvcResult pubRes = mockMvc.perform(post("/api/social/publish")
                            .header("Authorization", "Bearer " + ownerToken)
                            .header("X-Organization-Id", orgId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(publishPayload))
                    .andExpect(status().isAccepted())
                    .andExpect(jsonPath("$.targets.length()").value(4))
                    .andReturn();

            postId = objectMapper.readTree(pubRes.getResponse().getContentAsString()).get("id").asLong();

            // Process queued targets
            List<SocialPostTarget> queued = targetRepo.findByStatusOrderByCreatedAtAsc(SocialPublishStatus.QUEUED);
            assertThat(queued).hasSize(4);
            for (SocialPostTarget target : queued) {
                publishService.processTarget(target);
            }

            // Verify vertical 9:16 artifact stored and all 4 targets PUBLISHED
            SocialPost completedPost = postRepo.findById(postId).orElseThrow();
            assertThat(completedPost.getVerticalStorageKey()).isNotBlank();
            assertThat(tempStorageDir.resolve(completedPost.getVerticalStorageKey())).exists();

            mockMvc.perform(get("/api/social/posts")
                            .header("Authorization", "Bearer " + ownerToken)
                            .header("X-Organization-Id", orgId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].targets[0].status").value("PUBLISHED"))
                    .andExpect(jsonPath("$.content[0].targets[1].status").value("PUBLISHED"))
                    .andExpect(jsonPath("$.content[0].targets[2].status").value("PUBLISHED"))
                    .andExpect(jsonPath("$.content[0].targets[3].status").value("PUBLISHED"));

            // Simulate a failed target and verify retry endpoint
            SocialPostTarget firstTarget = targetRepo.findById(queued.get(0).getId()).orElseThrow();
            firstTarget.setStatus(SocialPublishStatus.FAILED);
            firstTarget.setErrorMessage("Simulated network glitch");
            targetRepo.save(firstTarget);

            mockMvc.perform(post("/api/social/posts/" + postId + "/targets/" + firstTarget.getId() + "/retry")
                            .header("Authorization", "Bearer " + ownerToken)
                            .header("X-Organization-Id", orgId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.targets[0].status").value("QUEUED"));

            publishService.processTarget(targetRepo.findById(firstTarget.getId()).orElseThrow());
            assertThat(targetRepo.findById(firstTarget.getId()).orElseThrow().getStatus())
                    .isEqualTo(SocialPublishStatus.PUBLISHED);

            // Disconnect account
            mockMvc.perform(delete("/api/social/accounts/" + xId)
                            .header("Authorization", "Bearer " + ownerToken)
                            .header("X-Organization-Id", orgId))
                    .andExpect(status().isOk());
        } finally {
            Files.deleteIfExists(sampleMp4);
            if (postId != null) {
                postRepo.deleteById(postId);
            }
            for (Long accId : accountIds) {
                accountRepo.deleteById(accId);
            }
            if (videoId != null) {
                videoRepo.deleteById(videoId);
            }
            if (orgId != null) {
                memberRepo.deleteAllInBatch(memberRepo.findByOrganizationIdOrderByCreatedAtAsc(orgId));
                organizationRepo.deleteById(orgId);
            }
            for (Long uid : new Long[]{ownerId, viewerId}) {
                if (uid != null) {
                    memberRepo.deleteAllInBatch(memberRepo.findByUserIdOrderByCreatedAtAsc(uid));
                    var usage = usageRecordRepo.findByUserIdAndTimestampBetween(
                            uid, LocalDateTime.now().minusDays(1), LocalDateTime.now().plusDays(1));
                    usageRecordRepo.deleteAll(usage);
                    userRepo.findById(uid).ifPresent(userRepo::delete);
                }
            }
        }
    }

    private Long connectSandbox(String token, Long orgId, String platform, String handle) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/social/connect/" + platform)
                        .header("Authorization", "Bearer " + token)
                        .header("X-Organization-Id", orgId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("sandbox", true, "handle", handle))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sandboxConnected").value(true))
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString())
                .get("account").get("id").asLong();
    }

    private Long registerUser(String email, String password, String name) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", password,
                                "name", name))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asLong();
    }

    private String loginUser(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString());
        return json.get("token").asString();
    }

    private void generateSampleMp4(Path output) throws Exception {
        ProcessBuilder pb = new ProcessBuilder(
                "ffmpeg", "-y",
                "-f", "lavfi", "-i", "testsrc=duration=2:size=1280x720:rate=24",
                "-f", "lavfi", "-i", "sine=frequency=440:duration=2",
                "-c:v", "libx264", "-pix_fmt", "yuv420p",
                "-c:a", "aac", "-shortest",
                output.toAbsolutePath().toString()
        );
        pb.redirectErrorStream(true);
        Process p = pb.start();
        String ffmpegOut = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        int exit = p.waitFor();
        assertThat(exit).as("ffmpeg output: %s", ffmpegOut).isEqualTo(0);
    }
}
