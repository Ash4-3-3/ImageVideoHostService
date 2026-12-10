package org.ashwin.saas_streamhost;

import org.ashwin.saas_streamhost.Repository.CollectionRepo;
import org.ashwin.saas_streamhost.Repository.ImageRepo;
import org.ashwin.saas_streamhost.Repository.TranscodeJobRepo;
import org.ashwin.saas_streamhost.Repository.UsageRecordRepo;
import org.ashwin.saas_streamhost.Repository.UserRepo;
import org.ashwin.saas_streamhost.Repository.VideoRepo;
import org.ashwin.saas_streamhost.model.TranscodeJob;
import org.ashwin.saas_streamhost.model.User;
import org.ashwin.saas_streamhost.service.TranscodeService;
import org.ashwin.saas_streamhost.service.TranscodeWorker;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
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
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Extended end-to-end test covering auth, upload, real FFmpeg HLS transcoding,
 * thumbnail extraction, streaming/presigned endpoints, and deletion using local storage.
 */
@SpringBootTest
@AutoConfigureMockMvc
class VideoPipelineIntegrationTest {

    @TempDir
    static Path tempStorageDir;

    @DynamicPropertySource
    static void storageProps(DynamicPropertyRegistry registry) {
        registry.add("storage.type", () -> "local");
        registry.add("storage.local-dir", () -> tempStorageDir.toAbsolutePath().toString());
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TranscodeService transcodeService;

    @Autowired
    private TranscodeJobRepo transcodeJobRepo;

    @Autowired
    private UsageRecordRepo usageRecordRepo;

    @Autowired
    private VideoRepo videoRepo;

    @Autowired
    private ImageRepo imageRepo;

    @Autowired
    private CollectionRepo collectionRepo;

    @Autowired
    private UserRepo userRepo;

    @MockitoBean
    private TranscodeWorker transcodeWorker;

    @Test
    void uploadTranscodeAndStreamVideoEndToEndWithLocalStorage() throws Exception {

        String email = "pipeline-test-" + UUID.randomUUID() + "@example.com";
        String password = "testpassword123";
        Long userId = null;
        Long videoId = null;
        Long imageId = null;
        Long collectionId = null;
        Path tempVideo = Files.createTempFile("pipeline-sample-", ".mp4");

        try {
            generateSampleMp4(tempVideo);
            byte[] videoBytes = Files.readAllBytes(tempVideo);
            assertThat(videoBytes.length).isGreaterThan(1000);

            String registerPayload = objectMapper.writeValueAsString(Map.of(
                    "email", email,
                    "password", password,
                    "name", "Pipeline Tester"
            ));
            MvcResult regResult = mockMvc.perform(post("/api/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(registerPayload))
                    .andExpect(status().isCreated())
                    .andReturn();

            JsonNode regJson = objectMapper.readTree(regResult.getResponse().getContentAsString());
            userId = regJson.get("id").asLong();

            String loginPayload = objectMapper.writeValueAsString(Map.of(
                    "email", email,
                    "password", password
            ));
            MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginPayload))
                    .andExpect(status().isOk())
                    .andReturn();

            JsonNode loginJson = objectMapper.readTree(loginResult.getResponse().getContentAsString());
            assertThat(loginJson.get("plan").asString()).isEqualTo("FREE");
            String token = loginJson.get("token").asString();

            byte[] pngBytes = generateSamplePng(320, 240);
            MockMultipartFile imageFile = new MockMultipartFile(
                    "imageFile", "sample.png", "image/png", pngBytes);

            MvcResult imgUploadResult = mockMvc.perform(multipart("/api/image/upload")
                            .file(imageFile)
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.width").value(320))
                    .andExpect(jsonPath("$.height").value(240))
                    .andReturn();
            imageId = objectMapper.readTree(imgUploadResult.getResponse().getContentAsString())
                    .get("id").asLong();

            mockMvc.perform(get("/api/image/" + imageId)
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.width").value(320))
                    .andExpect(jsonPath("$.height").value(240))
                    .andExpect(result -> {
                        String sha = objectMapper.readTree(result.getResponse().getContentAsString())
                                .get("checksumSha256").asString();
                        assertThat(sha).hasSize(64);
                    });

            mockMvc.perform(delete("/api/image/delete/" + imageId)
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk());
            imageId = null;

            String colPayload = objectMapper.writeValueAsString(Map.of(
                    "name", "Metadata Test Collection",
                    "description", "Verified collection metadata"
            ));
            MvcResult colCreateResult = mockMvc.perform(post("/collection/create")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(colPayload)
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.name").value("Metadata Test Collection"))
                    .andExpect(jsonPath("$.description").value("Verified collection metadata"))
                    .andReturn();
            collectionId = objectMapper.readTree(colCreateResult.getResponse().getContentAsString())
                    .get("id").asLong();

            mockMvc.perform(get("/collection/" + collectionId)
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.name").value("Metadata Test Collection"))
                    .andExpect(jsonPath("$.description").value("Verified collection metadata"))
                    .andExpect(jsonPath("$.createdAt").isNotEmpty());

            MockMultipartFile multipartFile = new MockMultipartFile(
                    "videoFile", "sample.mp4", "video/mp4", videoBytes);

            MvcResult uploadResult = mockMvc.perform(multipart("/api/video/upload")
                            .file(multipartFile)
                            .param("title", "Sample Pipeline Video")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.title").value("Sample Pipeline Video"))
                    .andExpect(jsonPath("$.width").doesNotExist())
                    .andReturn();

            JsonNode uploadJson = objectMapper.readTree(uploadResult.getResponse().getContentAsString());
            videoId = uploadJson.get("id").asLong();
            String originalKey = "users/" + userId + "/videos/" + videoId + "/sample.mp4";
            assertThat(tempStorageDir.resolve(originalKey)).exists();

            MvcResult transcodeResult = mockMvc.perform(post("/api/video/" + videoId + "/transcode")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isAccepted())
                    .andExpect(jsonPath("$.status").value("QUEUED"))
                    .andReturn();

            long jobId = objectMapper.readTree(transcodeResult.getResponse().getContentAsString())
                    .get("id").asLong();

            mockMvc.perform(post("/api/video/" + videoId + "/transcode")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isBadRequest());

            TranscodeJob queuedJob = transcodeService.getJob(jobId);
            transcodeService.processJob(queuedJob);

            mockMvc.perform(get("/api/video/" + videoId + "/transcode/status")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("COMPLETED"))
                    .andExpect(jsonPath("$.hlsPlaylistUrl").value("http://localhost:8080/api/video/" + videoId + "/hls/master.m3u8"))
                    .andExpect(jsonPath("$.dashManifestUrl").value("http://localhost:8080/api/video/" + videoId + "/dash/manifest.mpd"));

            mockMvc.perform(get("/api/video/" + videoId)
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.width").value(1280))
                    .andExpect(jsonPath("$.height").value(720))
                    .andExpect(jsonPath("$.videoCodec").value("h264"))
                    .andExpect(jsonPath("$.audioCodec").value("aac"))
                    .andExpect(jsonPath("$.hlsPlaylistUrl").value("http://localhost:8080/api/video/" + videoId + "/hls/master.m3u8"))
                    .andExpect(jsonPath("$.dashManifestUrl").value("http://localhost:8080/api/video/" + videoId + "/dash/manifest.mpd"))
                    .andExpect(jsonPath("$.renditions[0]").value("360p"))
                    .andExpect(jsonPath("$.renditions[1]").value("720p"));

            String hlsPrefix = "users/" + userId + "/videos/" + videoId + "/hls/";
            String masterKey = hlsPrefix + "master.m3u8";
            String dashPrefix = "users/" + userId + "/videos/" + videoId + "/dash/";
            String dashKey = dashPrefix + "manifest.mpd";
            String thumbKey = "users/" + userId + "/videos/" + videoId + "/thumbnails/thumb.jpg";

            assertThat(tempStorageDir.resolve(masterKey)).exists();
            assertThat(tempStorageDir.resolve(hlsPrefix + "360p/stream.m3u8")).exists();
            assertThat(tempStorageDir.resolve(hlsPrefix + "720p/stream.m3u8")).exists();
            assertThat(tempStorageDir.resolve(dashKey)).exists();
            assertThat(tempStorageDir.resolve(dashPrefix + "init-stream0.m4s")).exists();
            assertThat(tempStorageDir.resolve(dashPrefix + "chunk-stream0-00001.m4s")).exists();
            assertThat(tempStorageDir.resolve(thumbKey)).exists();

            String masterPlaylist = Files.readString(tempStorageDir.resolve(masterKey), StandardCharsets.UTF_8);
            assertThat(masterPlaylist)
                    .contains("#EXTM3U")
                    .contains("360p/stream.m3u8")
                    .contains("720p/stream.m3u8");

            mockMvc.perform(get("/api/video/stream/" + videoId))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Type", "video/mp4"))
                    .andExpect(result -> assertThat(result.getResponse().getContentAsByteArray()).isEqualTo(videoBytes));

            mockMvc.perform(get("/api/video/" + videoId + "/hls"))
                    .andExpect(status().isFound())
                    .andExpect(header().string("Location", "/api/video/" + videoId + "/hls/master.m3u8"));

            mockMvc.perform(get("/api/video/" + videoId + "/hls/master.m3u8"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Type", "application/vnd.apple.mpegurl"))
                    .andExpect(result -> assertThat(result.getResponse().getContentAsString()).contains("720p/stream.m3u8"));

            mockMvc.perform(get("/api/video/" + videoId + "/hls/360p/stream.m3u8"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Type", "application/vnd.apple.mpegurl"))
                    .andExpect(result -> assertThat(result.getResponse().getContentAsString()).contains("segment_000.ts"));

            mockMvc.perform(get("/api/video/" + videoId + "/hls/360p/segment_000.ts"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Type", "video/MP2T"));

            mockMvc.perform(get("/api/video/" + videoId + "/dash"))
                    .andExpect(status().isFound())
                    .andExpect(header().string("Location", "/api/video/" + videoId + "/dash/manifest.mpd"));

            mockMvc.perform(get("/api/video/" + videoId + "/dash/manifest.mpd"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Type", "application/dash+xml"))
                    .andExpect(result -> assertThat(result.getResponse().getContentAsString()).contains("<MPD"));

            mockMvc.perform(get("/api/video/" + videoId + "/dash/init-stream0.m4s"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Type", "video/iso.segment"));

            mockMvc.perform(get("/api/video/" + videoId + "/dash/chunk-stream0-00001.m4s"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Type", "video/iso.segment"));

            MvcResult reTranscodeResult = mockMvc.perform(post("/api/video/" + videoId + "/transcode")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isAccepted())
                    .andExpect(jsonPath("$.status").value("QUEUED"))
                    .andReturn();
            long reJobId = objectMapper.readTree(reTranscodeResult.getResponse().getContentAsString())
                    .get("id").asLong();
            transcodeService.processJob(transcodeService.getJob(reJobId));

            mockMvc.perform(get("/api/video/" + videoId + "/transcode/status")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("COMPLETED"))
                    .andExpect(jsonPath("$.dashManifestUrl").value("http://localhost:8080/api/video/" + videoId + "/dash/manifest.mpd"));

            mockMvc.perform(get("/api/video/" + videoId + "/thumbnail"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Type", "image/jpeg"))
                    .andExpect(result -> assertThat(result.getResponse().getContentAsByteArray().length).isGreaterThan(500));

            MvcResult presignedResult = mockMvc.perform(get("/api/video/presigned/" + videoId)
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andReturn();

            String presignedUrl = objectMapper.readTree(presignedResult.getResponse().getContentAsString())
                    .get("url").asString();

            mockMvc.perform(get(URI.create(presignedUrl)))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Type", "video/mp4"))
                    .andExpect(result -> assertThat(result.getResponse().getContentAsByteArray()).isEqualTo(videoBytes));

            mockMvc.perform(delete("/api/video/" + videoId)
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk());
            videoId = null;

            assertThat(tempStorageDir.resolve(originalKey)).doesNotExist();
            assertThat(tempStorageDir.resolve(masterKey)).doesNotExist();
            assertThat(tempStorageDir.resolve(dashKey)).doesNotExist();
            assertThat(tempStorageDir.resolve(thumbKey)).doesNotExist();
        } finally {
            Files.deleteIfExists(tempVideo);
            if (imageId != null) {
                imageRepo.deleteById(imageId);
            }
            if (videoId != null) {
                videoRepo.deleteById(videoId);
            }
            if (collectionId != null) {
                collectionRepo.deleteById(collectionId);
            }
            if (userId != null) {
                var jobs = transcodeJobRepo.findByUserIdOrderByCreatedAtDesc(userId, Pageable.unpaged());
                transcodeJobRepo.deleteAll(jobs.getContent());
                var usage = usageRecordRepo.findByUserIdAndTimestampBetween(
                        userId, LocalDateTime.now().minusDays(1), LocalDateTime.now().plusDays(1));
                usageRecordRepo.deleteAll(usage);
                User u = userRepo.findById(userId).orElse(null);
                if (u != null) {
                    userRepo.delete(u);
                }
            }
        }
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
        assertThat(exit).as("ffmpeg sample generation output: %s", ffmpegOut).isEqualTo(0);
    }

    private byte[] generateSamplePng(int width, int height) throws Exception {
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }
}
