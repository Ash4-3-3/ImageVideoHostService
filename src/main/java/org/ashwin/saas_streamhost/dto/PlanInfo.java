package org.ashwin.saas_streamhost.dto;

import org.ashwin.saas_streamhost.model.Plan;
import org.ashwin.saas_streamhost.model.PlanLimits;

import java.util.List;
import java.util.Map;

public record PlanInfo(
        String name,
        String price,
        Map<String, String> limits,
        List<String> features
) {
    public static List<PlanInfo> allPlans() {
        return List.of(
                fromPlan(Plan.FREE, "$0/mo"),
                fromPlan(Plan.PRO, "$19/mo"),
                fromPlan(Plan.BUSINESS, "$99/mo")
        );
    }

    private static PlanInfo fromPlan(Plan plan, String price) {
        PlanLimits l = PlanLimits.forPlan(plan);
        return new PlanInfo(
                plan.name(),
                price,
                Map.ofEntries(
                        Map.entry("storage", formatBytes(l.maxStorageBytes())),
                        Map.entry("bandwidth", formatBytes(l.maxBandwidthBytesPerMonth()) + "/mo"),
                        Map.entry("transforms", l.isUnlimitedTransforms() ? "Unlimited" : l.maxTransformsPerMonth() + "/mo"),
                        Map.entry("maxFileSize", formatBytes(l.maxFileSizeBytes())),
                        Map.entry("collections", l.isUnlimitedCollections() ? "Unlimited" : String.valueOf(l.maxCollections())),
                        Map.entry("apiKeys", String.valueOf(l.maxApiKeys())),
                        Map.entry("transcodeMinutes", l.isUnlimitedTranscoding() ? "Unlimited" : l.maxTranscodeMinutesPerMonth() + " min/mo"),
                        Map.entry("maxVideoDuration", (l.maxInputDurationSecs() / 60) + " min"),
                        Map.entry("autoTranscode", String.valueOf(l.autoTranscodeOnUpload()))
                ),
                switch (plan) {
                    case FREE -> List.of("Basic image & video hosting", "Public CDN links",
                            "2 API keys", "5 collections", "10 min transcoding/mo");
                    case PRO -> List.of("Image transformations (resize, crop, WebP)",
                            "50K transforms/mo", "HLS adaptive streaming", "120 min transcoding/mo",
                            "Auto-transcode on upload", "Presigned URLs", "50 collections");
                    case BUSINESS -> List.of("Unlimited transforms", "Unlimited transcoding",
                            "500 GB storage", "2 TB bandwidth", "50 API keys",
                            "HLS adaptive streaming", "Custom domains (coming soon)");
                }
        );
    }

    private static String formatBytes(long bytes) {
        if (bytes >= 1_099_511_627_776L) return (bytes / 1_099_511_627_776L) + " TB";
        if (bytes >= 1_073_741_824L) return (bytes / 1_073_741_824L) + " GB";
        if (bytes >= 1_048_576L) return (bytes / 1_048_576L) + " MB";
        return bytes + " B";
    }
}
