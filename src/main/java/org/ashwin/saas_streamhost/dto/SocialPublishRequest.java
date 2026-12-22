package org.ashwin.saas_streamhost.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.ashwin.saas_streamhost.model.SocialPostFormat;
import org.ashwin.saas_streamhost.model.UsageRecord;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
public class SocialPublishRequest {

    @NotNull(message = "Media type is required")
    private UsageRecord.ResourceType mediaType;

    @NotNull(message = "Media ID is required")
    private Long mediaId;

    private String caption;

    private String hashtags;

    private boolean verticalFormat9x16 = false;

    private String verticalCropMode = "blur";

    @NotEmpty(message = "At least one social account target is required")
    @Valid
    private List<TargetSpec> targets;

    @Getter
    @Setter
    @NoArgsConstructor
    public static class TargetSpec {
        @NotNull(message = "Account ID is required")
        private Long accountId;

        private SocialPostFormat postFormat;

        private String customCaption;
    }
}
