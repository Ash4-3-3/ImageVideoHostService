package org.ashwin.saas_streamhost.Repository;

import org.ashwin.saas_streamhost.model.TranscodeJob;
import org.ashwin.saas_streamhost.model.TranscodeStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface TranscodeJobRepo extends JpaRepository<TranscodeJob, Long> {

    Optional<TranscodeJob> findTopByVideoIdOrderByCreatedAtDesc(Long videoId);

    List<TranscodeJob> findByStatusOrderByCreatedAtAsc(TranscodeStatus status);

    Page<TranscodeJob> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    @Query("SELECT COALESCE(SUM(t.inputDurationSecs), 0) FROM TranscodeJob t " +
            "WHERE t.userId = :userId AND t.status = 'COMPLETED' " +
            "AND t.completedAt BETWEEN :start AND :end")
    long sumTranscodedSecondsInPeriod(@Param("userId") Long userId,
                                      @Param("start") LocalDateTime start,
                                      @Param("end") LocalDateTime end);
}
