package org.ashwin.saas_streamhost.Repository;

import org.ashwin.saas_streamhost.model.UsageRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface UsageRecordRepo extends JpaRepository<UsageRecord, Long> {

    List<UsageRecord> findByUserIdAndTimestampBetween(Long userId, LocalDateTime start, LocalDateTime end);

    @Query("SELECT COALESCE(SUM(u.bytes), 0) FROM UsageRecord u " +
            "WHERE u.userId = :userId AND u.eventType = 'DOWNLOAD' " +
            "AND u.timestamp BETWEEN :start AND :end")
    long sumBandwidthBytes(@Param("userId") Long userId,
                           @Param("start") LocalDateTime start,
                           @Param("end") LocalDateTime end);

    @Query("SELECT COUNT(u) FROM UsageRecord u " +
            "WHERE u.userId = :userId AND u.eventType = 'TRANSFORM' " +
            "AND u.timestamp BETWEEN :start AND :end")
    long countTransforms(@Param("userId") Long userId,
                         @Param("start") LocalDateTime start,
                         @Param("end") LocalDateTime end);
}
