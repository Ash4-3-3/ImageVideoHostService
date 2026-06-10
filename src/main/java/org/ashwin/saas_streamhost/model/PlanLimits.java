package org.ashwin.saas_streamhost.model;

public record PlanLimits(
        long maxStorageBytes,
        long maxBandwidthBytesPerMonth,
        long maxTransformsPerMonth,
        long maxFileSizeBytes,
        int maxCollections,
        int maxApiKeys
) {

    private static final long GB = 1_073_741_824L;
    private static final long MB = 1_048_576L;
    private static final long TB = 1_099_511_627_776L;

    public static PlanLimits forPlan(Plan plan) {
        return switch (plan) {
            case FREE -> new PlanLimits(1 * GB, 5 * GB, 500, 25 * MB, 5, 2);
            case PRO -> new PlanLimits(50 * GB, 200 * GB, 50_000, 200 * MB, 50, 10);
            case BUSINESS -> new PlanLimits(500 * GB, 2 * TB, -1, 500 * MB, -1, 50);
        };
    }

    public boolean isUnlimitedTransforms() {
        return maxTransformsPerMonth == -1;
    }

    public boolean isUnlimitedCollections() {
        return maxCollections == -1;
    }
}
