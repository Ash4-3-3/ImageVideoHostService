package org.ashwin.saas_streamhost.service;

import net.coobird.thumbnailator.Thumbnails;
import net.coobird.thumbnailator.geometry.Positions;
import org.ashwin.saas_streamhost.dto.ImageTransformParams;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

@Service
public class ImageTransformService {

    public byte[] transform(byte[] original, String contentType, ImageTransformParams params) throws IOException {
        params.validate();

        BufferedImage sourceImage = ImageIO.read(new ByteArrayInputStream(original));
        if (sourceImage == null) {
            throw new IOException("Unable to decode image — unsupported format");
        }

        String outputFormat = resolveOutputFormat(params.getFormat(), contentType);
        double quality = params.getQuality() / 100.0;

        Thumbnails.Builder<BufferedImage> builder = Thumbnails.of(sourceImage);

        if (params.getWidth() != null && params.getHeight() != null) {
            switch (params.getFit()) {
                case "cover" -> builder.size(params.getWidth(), params.getHeight())
                        .crop(Positions.CENTER);
                case "fill" -> builder.forceSize(params.getWidth(), params.getHeight());
                default -> builder.size(params.getWidth(), params.getHeight())
                        .keepAspectRatio(true);
            }
        } else if (params.getWidth() != null) {
            double scale = (double) params.getWidth() / sourceImage.getWidth();
            builder.scale(scale);
        } else if (params.getHeight() != null) {
            double scale = (double) params.getHeight() / sourceImage.getHeight();
            builder.scale(scale);
        } else {
            builder.scale(1.0);
        }

        builder.outputQuality(quality);
        builder.outputFormat(outputFormat);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        builder.toOutputStream(out);
        return out.toByteArray();
    }

    private static final boolean WEBP_WRITABLE = checkWebpWritable();

    public String resolveOutputFormat(String requestedFormat, String originalContentType) {
        if (requestedFormat != null) {
            return switch (requestedFormat.toLowerCase()) {
                case "webp" -> WEBP_WRITABLE ? "webp" : "png";
                case "png" -> "png";
                default -> "jpeg";
            };
        }
        if (originalContentType != null) {
            if (originalContentType.contains("png")) return "png";
            if (originalContentType.contains("webp") && WEBP_WRITABLE) return "webp";
        }
        return "jpeg";
    }

    private static boolean checkWebpWritable() {
        try {
            BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            return ImageIO.write(probe, "webp", out) && out.size() > 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public String toMimeType(String format) {
        return switch (format) {
            case "png" -> "image/png";
            case "webp" -> "image/webp";
            default -> "image/jpeg";
        };
    }
}
