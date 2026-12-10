package org.ashwin.saas_streamhost.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Collection {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private String description;

    @ManyToOne
    @JoinColumn(name = "user_id")
    @JsonIgnoreProperties({"images", "videos", "collections", "apiKeys"})
    private User user;

    @ManyToOne
    @JoinColumn(name = "organization_id")
    private Organization organization;

    @Column(unique = true)
    private String shareToken;

    private Boolean isPublic = false;

    public boolean isPublic() {
        return Boolean.TRUE.equals(isPublic);
    }

    public void setPublic(boolean isPublic) {
        this.isPublic = isPublic;
    }

    @OneToMany(mappedBy = "collection")
    private List<Image> images;

    @OneToMany(mappedBy = "collection")
    private List<Video> videos;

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
