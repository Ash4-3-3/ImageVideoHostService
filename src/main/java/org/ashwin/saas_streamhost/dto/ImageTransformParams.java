package org.ashwin.saas_streamhost.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ImageTransformParams {

    private Integer width;
    private Integer height;
    private String format;
    private int quality = 80;
    private String fit = "contain";

    public boolean hasTransform() {
        return width != null || height != null || format != null;
    }

    public String toCacheKey() {
        return String.format("w%d_h%d_f%s_q%d_%s",
                width != null ? width : 0,
                height != null ? height : 0,
                format != null ? format : "orig",
                quality,
                fit);
    }

    public void validate() {
        if (width != null) width = Math.min(Math.max(width, 1), 4096);
        if (height != null) height = Math.min(Math.max(height, 1), 4096);
        quality = Math.min(Math.max(quality, 1), 100);
        if (format != null && !format.matches("jpeg|png|webp")) {
            format = null;
        }
        if (!fit.matches("contain|cover|fill")) {
            fit = "contain";
        }
    }
}
