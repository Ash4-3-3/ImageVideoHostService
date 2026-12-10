package org.ashwin.saas_streamhost.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "transcode_jobs", indexes = {
        @Index(name = "idx_tj_video", columnList = "videoId"),
        @Index(name = "idx_tj_user_status", columnList = "userId, status")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class TranscodeJob {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long videoId;

    @Column(nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TranscodeStatus status;

    @Column(columnDefinition = "TEXT")
    private String errorMessage;

    private String hlsMasterKey;

    private String dashManifestKey;

    private String thumbnailKey;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "transcode_job_renditions", joinColumns = @JoinColumn(name = "job_id"))
    @Column(name = "rendition")
    private List<String> renditions = new ArrayList<>();

    private Integer inputDurationSecs;

    private Integer processingTimeSecs;

    private LocalDateTime createdAt;
    private LocalDateTime startedAt;
    private LocalDateTime completedAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
        if (this.status == null) {
            this.status = TranscodeStatus.QUEUED;
        }
    }
}
