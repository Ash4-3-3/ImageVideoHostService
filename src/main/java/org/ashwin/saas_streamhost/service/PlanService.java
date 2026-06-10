package org.ashwin.saas_streamhost.service;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.Repository.CollectionRepo;
import org.ashwin.saas_streamhost.Repository.ImageRepo;
import org.ashwin.saas_streamhost.Repository.UserRepo;
import org.ashwin.saas_streamhost.Repository.VideoRepo;
import org.ashwin.saas_streamhost.exception.QuotaExceededException;
import org.ashwin.saas_streamhost.model.Plan;
import org.ashwin.saas_streamhost.model.PlanLimits;
import org.ashwin.saas_streamhost.model.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PlanService {

    private final UserRepo userRepo;
    private final ImageRepo imageRepo;
    private final VideoRepo videoRepo;
    private final CollectionRepo collectionRepo;
    private final UsageTrackingService usageTrackingService;

    @Transactional(readOnly = true)
    public PlanLimits getCurrentLimits(User user) {
        return PlanLimits.forPlan(user.getPlan());
    }

    @Transactional
    public User upgradePlan(User user, Plan newPlan) {
        user.setPlan(newPlan);
        return userRepo.save(user);
    }

    public void checkStorageQuota(User user, long fileSizeBytes) {
        PlanLimits limits = getCurrentLimits(user);

        if (fileSizeBytes > limits.maxFileSizeBytes()) {
            throw new QuotaExceededException("file size", user.getPlan(),
                    limits.maxFileSizeBytes(), fileSizeBytes);
        }

        long currentStorage = getCurrentStorageUsed(user);
        if (currentStorage + fileSizeBytes > limits.maxStorageBytes()) {
            throw new QuotaExceededException("storage", user.getPlan(),
                    limits.maxStorageBytes(), currentStorage);
        }
    }

    public void checkTransformQuota(User user) {
        PlanLimits limits = getCurrentLimits(user);
        if (limits.isUnlimitedTransforms()) return;

        long used = usageTrackingService.getTransformCountThisMonth(user);
        if (used >= limits.maxTransformsPerMonth()) {
            throw new QuotaExceededException("transforms", user.getPlan(),
                    limits.maxTransformsPerMonth(), used);
        }
    }

    public void checkBandwidthQuota(User user, long bytes) {
        PlanLimits limits = getCurrentLimits(user);
        long used = usageTrackingService.getBandwidthUsedThisMonth(user);
        if (used + bytes > limits.maxBandwidthBytesPerMonth()) {
            throw new QuotaExceededException("bandwidth", user.getPlan(),
                    limits.maxBandwidthBytesPerMonth(), used);
        }
    }

    public void checkCollectionQuota(User user) {
        PlanLimits limits = getCurrentLimits(user);
        if (limits.isUnlimitedCollections()) return;

        long count = collectionRepo.countByUserId(user.getId());
        if (count >= limits.maxCollections()) {
            throw new QuotaExceededException("collections", user.getPlan(),
                    limits.maxCollections(), count);
        }
    }

    public long getCurrentStorageUsed(User user) {
        Long imageBytes = imageRepo.sumSizeByUserId(user.getId());
        Long videoBytes = videoRepo.sumSizeByUserId(user.getId());
        return (imageBytes != null ? imageBytes : 0) + (videoBytes != null ? videoBytes : 0);
    }
}
