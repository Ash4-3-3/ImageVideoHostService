package org.ashwin.saas_streamhost.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;


@Service
public class FFmpegService {

    @Value("${ffmpeg.path:ffmpeg}")
    private String ffmpegPath;

    @Value("${ffmpeg.probe-path:ffprobe}")
    private String ffprobePath;

    @Value("${transcode.hls-segment-duration:6}")
    private int hlsSegmentDuration;

    public record ProbeResult(
            int durationSecs,
            int width,
            int height,
            String videoCodec,
            String audioCodec
    ) {}

    public record Rendition(
            String name,
            int width,
            int height,
            int videoBitrateKbps,
            int audioBitrateKbps
    ) {}

    public static final List<Rendition> ALL_RENDITIONS = List.of(
            new Rendition("360p", 640, 360, 800, 96),
            new Rendition("480p", 854, 480, 1400, 128),
            new Rendition("720p", 1280, 720, 2800, 128),
            new Rendition("1080p", 1920, 1080, 5000, 192)
    );

    public static List<Rendition> resolveRenditions(List<String> names) {
        if (names == null || names.isEmpty()) {
            return List.of(ALL_RENDITIONS.get(0), ALL_RENDITIONS.get(2));
        }
        return ALL_RENDITIONS.stream()
                .filter(r -> names.contains(r.name()))
                .toList();
    }

    public ProbeResult probe(Path inputFile) throws IOException, InterruptedException {
        List<String> cmd = List.of(
                ffprobePath,
                "-v", "error",
                "-show_entries", "format=duration",
                "-show_entries", "stream=width,height,codec_name,codec_type",
                "-of", "csv=p=0:s=,",
                inputFile.toAbsolutePath().toString()
        );

        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(true);
        Process process = pb.start();

        String output;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            output = String.join("\n", reader.lines().toList());
        }

        int exitCode = process.waitFor();
        if (exitCode != 0) {
            throw new IOException("ffprobe failed (exit " + exitCode + "): " + output);
        }

        return parseProbeOutput(output);
    }

    private ProbeResult parseProbeOutput(String output) {
        int width = 0, height = 0, durationSecs = 0;
        String videoCodec = "unknown", audioCodec = "unknown";

        for (String line : output.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;

            String[] parts = trimmed.split(",");

            if (parts.length >= 4 && "video".equals(parts[1])) {
                videoCodec = parts[0];
                try {
                    width = Integer.parseInt(parts[2]);
                    height = Integer.parseInt(parts[3]);
                } catch (NumberFormatException ignored) {}
            } else if (parts.length >= 4 && "video".equals(parts[parts.length - 1])) {
                videoCodec = parts[0];
                try {
                    width = Integer.parseInt(parts[1]);
                    height = Integer.parseInt(parts[2]);
                } catch (NumberFormatException ignored) {}
            }

            if (parts.length >= 2 && "audio".equals(parts[1])) {
                audioCodec = parts[0];
            }

            try {
                double dur = Double.parseDouble(parts[0]);
                if (dur > 0) durationSecs = (int) Math.ceil(dur);
            } catch (NumberFormatException ignored) {}
        }

        return new ProbeResult(durationSecs, width, height, videoCodec, audioCodec);
    }

    public void transcodeToHls(Path input, Path outputDir, List<Rendition> renditions)
            throws IOException, InterruptedException {

        Files.createDirectories(outputDir);

        for (Rendition r : renditions) {
            Path renditionDir = outputDir.resolve(r.name());
            Files.createDirectories(renditionDir);

            List<String> cmd = new ArrayList<>(List.of(
                    ffmpegPath, "-y", "-i", input.toAbsolutePath().toString(),
                    "-vf", scaleFilter(r),
                    "-c:v", "libx264", "-preset", "fast", "-crf", "23",
                    "-b:v", r.videoBitrateKbps() + "k",
                    "-maxrate", r.videoBitrateKbps() + "k",
                    "-bufsize", (r.videoBitrateKbps() * 2) + "k",
                    "-c:a", "aac", "-b:a", r.audioBitrateKbps() + "k", "-ac", "2",
                    "-f", "hls",
                    "-hls_time", String.valueOf(hlsSegmentDuration),
                    "-hls_list_size", "0",
                    "-hls_segment_filename", renditionDir.resolve("segment_%03d.ts").toString(),
                    renditionDir.resolve("stream.m3u8").toString()
            ));

            runProcess(cmd, "transcode " + r.name());
        }

        generateMasterPlaylist(outputDir, renditions);
    }

    public void transcodeToDash(Path input, Path outputDir, List<Rendition> renditions, boolean hasAudio)
            throws IOException, InterruptedException {
        Files.createDirectories(outputDir);

        List<String> cmd = new ArrayList<>(List.of(
                ffmpegPath, "-y", "-i", input.toAbsolutePath().toString()
        ));

        for (int i = 0; i < renditions.size(); i++) {
            Rendition r = renditions.get(i);
            cmd.addAll(List.of(
                    "-map", "0:v:0",
                    "-filter:v:" + i, scaleFilter(r),
                    "-c:v:" + i, "libx264",
                    "-preset", "fast",
                    "-crf", "23",
                    "-b:v:" + i, r.videoBitrateKbps() + "k",
                    "-maxrate:v:" + i, r.videoBitrateKbps() + "k",
                    "-bufsize:v:" + i, (r.videoBitrateKbps() * 2) + "k"
            ));
        }

        if (hasAudio) {
            cmd.addAll(List.of(
                    "-map", "0:a:0",
                    "-c:a", "aac",
                    "-b:a", "128k",
                    "-ac", "2"
            ));
        }

        cmd.addAll(List.of(
                "-f", "dash",
                "-dash_segment_type", "mp4",
                "-use_template", "1",
                "-use_timeline", "1",
                "-seg_duration", String.valueOf(hlsSegmentDuration),
                "-init_seg_name", "init-stream$RepresentationID$.$ext$",
                "-media_seg_name", "chunk-stream$RepresentationID$-$Number%05d$.$ext$",
                "-adaptation_sets", hasAudio ? "id=0,streams=v id=1,streams=a" : "id=0,streams=v",
                outputDir.resolve("manifest.mpd").toAbsolutePath().toString()
        ));

        runProcess(cmd, "dash transcode");
    }

    private static String scaleFilter(Rendition r) {
        return "scale=" + r.width() + ":" + r.height() +
                ":force_original_aspect_ratio=decrease,pad=" +
                r.width() + ":" + r.height() + ":(ow-iw)/2:(oh-ih)/2";
    }

    private void generateMasterPlaylist(Path outputDir, List<Rendition> renditions) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("#EXTM3U\n");

        for (Rendition r : renditions) {
            int totalBitrate = (r.videoBitrateKbps() + r.audioBitrateKbps()) * 1000;
            sb.append("#EXT-X-STREAM-INF:BANDWIDTH=")
                    .append(totalBitrate)
                    .append(",RESOLUTION=").append(r.width()).append("x").append(r.height())
                    .append(",NAME=\"").append(r.name()).append("\"\n");
            sb.append(r.name()).append("/stream.m3u8\n");
        }

        Files.writeString(outputDir.resolve("master.m3u8"), sb.toString());
    }

    public void extractThumbnail(Path input, Path output, int timestampSecs) throws IOException, InterruptedException {
        Files.createDirectories(output.getParent());

        List<String> cmd = List.of(
                ffmpegPath, "-y",
                "-ss", String.valueOf(timestampSecs),
                "-i", input.toAbsolutePath().toString(),
                "-vframes", "1",
                "-q:v", "2",
                "-vf", "scale=640:-1",
                output.toAbsolutePath().toString()
        );

        runProcess(cmd, "thumbnail extraction");
    }

    public void transcodeVertical9x16(Path input, Path output, String mode)
            throws IOException, InterruptedException {
        Files.createDirectories(output.getParent());

        ProbeResult probe = probe(input);
        boolean hasAudio = probe.audioCodec() != null && !"unknown".equals(probe.audioCodec());
        boolean cropMode = "crop".equalsIgnoreCase(mode);

        String filterComplex = cropMode
                ? "[0:v]scale=1080:1920:force_original_aspect_ratio=increase,crop=1080:1920,setsar=1[v]"
                : "[0:v]scale=1080:1920:force_original_aspect_ratio=increase,crop=1080:1920,boxblur=20:5[bg];"
                + "[0:v]scale=1080:1920:force_original_aspect_ratio=decrease[fg];"
                + "[bg][fg]overlay=(W-w)/2:(H-h)/2,setsar=1[v]";

        List<String> cmd = new ArrayList<>(List.of(
                ffmpegPath, "-y",
                "-i", input.toAbsolutePath().toString(),
                "-filter_complex", filterComplex,
                "-map", "[v]"
        ));

        if (hasAudio) {
            cmd.addAll(List.of("-map", "0:a?", "-c:a", "aac", "-b:a", "128k", "-ac", "2"));
        }

        cmd.addAll(List.of(
                "-c:v", "libx264", "-preset", "fast", "-crf", "22",
                "-pix_fmt", "yuv420p",
                "-movflags", "+faststart",
                output.toAbsolutePath().toString()
        ));

        runProcess(cmd, "9:16 vertical transcode");
    }

    private void runProcess(List<String> cmd, String taskName) throws IOException, InterruptedException {
        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(true);
        Process process = pb.start();

        String output;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            output = String.join("\n", reader.lines().toList());
        }

        int exitCode = process.waitFor();
        if (exitCode != 0) {
            throw new IOException("FFmpeg " + taskName + " failed with exit code " + exitCode + ": " + output);
        }
    }
}
