package org.ashwin.saas_streamhost.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import org.ashwin.saas_streamhost.exception.RateLimitExceededException;
import org.ashwin.saas_streamhost.model.Plan;
import org.ashwin.saas_streamhost.model.User;
import org.springframework.stereotype.Service;

import java.time.Duration;

@Service
public class RateLimitService {

    private final Cache<Long, Bucket> transformBuckets = Caffeine.newBuilder()
            .expireAfterAccess(Duration.ofMinutes(10))
            .maximumSize(10_000)
            .build();

    private final Cache<Long, Bucket> uploadBuckets = Caffeine.newBuilder()
            .expireAfterAccess(Duration.ofMinutes(10))
            .maximumSize(10_000)
            .build();

    public void checkTransformLimit(User user) {
        Bucket bucket = transformBuckets.get(user.getId(), id -> createTransformBucket(user.getPlan()));
        if (!bucket.tryConsume(1)) {
            throw new RateLimitExceededException(60);
        }
    }

    public void checkUploadLimit(User user) {
        Bucket bucket = uploadBuckets.get(user.getId(), id -> createUploadBucket());
        if (!bucket.tryConsume(1)) {
            throw new RateLimitExceededException(60);
        }
    }

    private Bucket createTransformBucket(Plan plan) {
        int capacity = switch (plan) {
            case FREE, PRO -> 100;
            case BUSINESS -> 500;
        };
        return Bucket.builder()
                .addLimit(Bandwidth.builder().capacity(capacity).refillGreedy(capacity, Duration.ofMinutes(1)).build())
                .build();
    }

    private Bucket createUploadBucket() {
        return Bucket.builder()
                .addLimit(Bandwidth.builder().capacity(20).refillGreedy(20, Duration.ofMinutes(1)).build())
                .build();
    }
}
