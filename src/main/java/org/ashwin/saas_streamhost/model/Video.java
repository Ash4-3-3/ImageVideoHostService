package org.ashwin.saas_streamhost.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "videos")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Video {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String title;

    private String description;

    private String link;

    private String contentType;

    private Long size;

    private Double duration;

    @Column(name = "storage_key")
    private String storageKey;

    private String hlsMasterKey;

    private String thumbnailKey;

    private String thumbnailUrl;

    private String hlsPlaylistUrl;

    @Enumerated(EnumType.STRING)
    private TranscodeStatus transcodeStatus;

    @ManyToOne
    @JoinColumn(name = "user_id")
    @JsonIgnoreProperties({"images", "videos", "collections", "apiKeys"})
    private User user;

    @ManyToOne
    @JoinColumn(name = "collection_id")
    @JsonIgnoreProperties({"images", "videos"})
    private Collection collection;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
