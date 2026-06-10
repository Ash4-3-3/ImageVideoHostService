package org.ashwin.saas_streamhost.service;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.Repository.UsageRecordRepo;
import org.ashwin.saas_streamhost.dto.UsageSummary;
import org.ashwin.saas_streamhost.model.PlanLimits;
import org.ashwin.saas_streamhost.model.UsageRecord;
import org.ashwin.saas_streamhost.model.User;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;

@Service
@RequiredArgsConstructor
public class UsageTrackingService {

    private final UsageRecordRepo usageRecordRepo;

    @Async("taskExecutor")
    public void recordEvent(User user, UsageRecord.EventType eventType,
                            UsageRecord.ResourceType resourceType, Long resourceId, Long bytes) {
        UsageRecord record = new UsageRecord();
        record.setUserId(user.getId());
        record.setEventType(eventType);
        record.setResourceType(resourceType);
        record.setResourceId(resourceId);
        record.setBytes(bytes != null ? bytes : 0);
        record.setTimestamp(LocalDateTime.now());
        usageRecordRepo.save(record);
    }

    public long getBandwidthUsedThisMonth(User user) {
        LocalDateTime[] range = currentMonthRange();
        return usageRecordRepo.sumBandwidthBytes(user.getId(), range[0], range[1]);
    }

    public long getTransformCountThisMonth(User user) {
        LocalDateTime[] range = currentMonthRange();
        return usageRecordRepo.countTransforms(user.getId(), range[0], range[1]);
    }

    public UsageSummary getSummary(User user, LocalDateTime from, LocalDateTime to,
                                  long currentStorageUsed) {
        PlanLimits limits = PlanLimits.forPlan(user.getPlan());

        long bandwidth = usageRecordRepo.sumBandwidthBytes(user.getId(), from, to);
        long transforms = usageRecordRepo.countTransforms(user.getId(), from, to);

        DateTimeFormatter fmt = DateTimeFormatter.ISO_LOCAL_DATE;
        return new UsageSummary(
                user.getPlan(),
                UsageSummary.QuotaUsage.of(currentStorageUsed, limits.maxStorageBytes()),
                UsageSummary.QuotaUsage.of(bandwidth, limits.maxBandwidthBytesPerMonth()),
                limits.isUnlimitedTransforms()
                        ? UsageSummary.QuotaUsage.unlimited(transforms)
                        : UsageSummary.QuotaUsage.of(transforms, limits.maxTransformsPerMonth()),
                from.format(fmt),
                to.format(fmt)
        );
    }

    private LocalDateTime[] currentMonthRange() {
        YearMonth ym = YearMonth.now();
        return new LocalDateTime[]{
                ym.atDay(1).atStartOfDay(),
                ym.atEndOfMonth().atTime(23, 59, 59)
        };
    }
}
