package org.ashwin.saas_streamhost.dto;

import org.ashwin.saas_streamhost.model.Plan;

public record UsageSummary(
        Plan plan,
        QuotaUsage storage,
        QuotaUsage bandwidth,
        QuotaUsage transforms,
        String periodFrom,
        String periodTo
) {
    public record QuotaUsage(long used, long limit, double percentage) {
        public static QuotaUsage of(long used, long limit) {
            double pct = limit > 0 ? Math.round(((double) used / limit) * 1000.0) / 10.0 : 0;
            return new QuotaUsage(used, limit, pct);
        }

        public static QuotaUsage unlimited(long used) {
            return new QuotaUsage(used, -1, 0);
        }
    }
}
