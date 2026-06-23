package org.ashwin.saas_streamhost.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "usage_records", indexes = {
        @Index(name = "idx_usage_user_timestamp", columnList = "userId, timestamp")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class UsageRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EventType eventType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ResourceType resourceType;

    private Long resourceId;

    @Column(nullable = false)
    private Long bytes;

    @Column(nullable = false)
    private LocalDateTime timestamp;

    @PrePersist
    protected void onCreate() {
        if (this.timestamp == null) {
            this.timestamp = LocalDateTime.now();
        }
    }

    public enum EventType {
        UPLOAD, DOWNLOAD, DELETE, TRANSFORM, TRANSCODE
    }

    public enum ResourceType {
        IMAGE, VIDEO
    }
}
