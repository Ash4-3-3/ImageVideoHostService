package org.ashwin.saas_streamhost.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "social_post_targets")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class SocialPostTarget {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "social_post_id", nullable = false)
    private SocialPost socialPost;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "social_account_id", nullable = false)
    private SocialAccount socialAccount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SocialPlatform platform;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SocialPostFormat postFormat;

    @Column(columnDefinition = "TEXT")
    private String customCaption;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SocialPublishStatus status = SocialPublishStatus.QUEUED;

    private String externalPostId;

    private String externalPostUrl;

    @Column(columnDefinition = "TEXT")
    private String errorMessage;

    private LocalDateTime publishedAt;

    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }
}
