package org.ashwin.saas_streamhost.exception;

import org.ashwin.saas_streamhost.model.Plan;

public class QuotaExceededException extends RuntimeException {

    private final Plan currentPlan;
    private final String quotaType;
    private final long limit;
    private final long used;

    public QuotaExceededException(String quotaType, Plan currentPlan, long limit, long used) {
        super(String.format("You have exceeded your %s plan %s limit. Upgrade for higher limits.",
                currentPlan.name(), quotaType));
        this.currentPlan = currentPlan;
        this.quotaType = quotaType;
        this.limit = limit;
        this.used = used;
    }

    public Plan getCurrentPlan() { return currentPlan; }
    public String getQuotaType() { return quotaType; }
    public long getLimit() { return limit; }
    public long getUsed() { return used; }
}
