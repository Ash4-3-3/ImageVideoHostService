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
                Map.of(
                        "storage", formatBytes(l.maxStorageBytes()),
                        "bandwidth", formatBytes(l.maxBandwidthBytesPerMonth()) + "/mo",
                        "transforms", l.isUnlimitedTransforms() ? "Unlimited" : l.maxTransformsPerMonth() + "/mo",
                        "maxFileSize", formatBytes(l.maxFileSizeBytes()),
                        "collections", l.isUnlimitedCollections() ? "Unlimited" : String.valueOf(l.maxCollections()),
                        "apiKeys", String.valueOf(l.maxApiKeys())
                ),
                switch (plan) {
                    case FREE -> List.of("Basic image & video hosting", "Public CDN links",
                            "2 API keys", "5 collections");
                    case PRO -> List.of("Image transformations (resize, crop, WebP)",
                            "50K transforms/mo", "Presigned URLs", "50 collections", "Priority support");
                    case BUSINESS -> List.of("Unlimited transforms", "500 GB storage",
                            "2 TB bandwidth", "50 API keys", "Custom domains (coming soon)");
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
