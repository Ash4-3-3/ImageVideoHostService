package org.ashwin.saas_streamhost.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "images")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Image {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String link;
    private String name;

    private String contentType;

    private Long size;

    private Integer width;

    private Integer height;

    @Column(length = 64)
    private String checksumSha256;

    @Column(name = "storage_key")
    private String storageKey;

    @ManyToOne
    @JoinColumn(name = "user_id")
    @JsonIgnoreProperties({"images", "videos", "collections", "apiKeys"})
    private User user;

    @ManyToOne
    @JoinColumn(name = "organization_id")
    private Organization organization;

    @Enumerated(EnumType.STRING)
    private Visibility visibility = Visibility.UNLISTED;

    @Column(columnDefinition = "TEXT")
    private String allowedEmbedDomains;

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