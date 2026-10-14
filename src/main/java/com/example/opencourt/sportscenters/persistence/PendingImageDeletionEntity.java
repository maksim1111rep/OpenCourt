package com.example.opencourt.sportscenters.persistence;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "pending_image_deletion")
public class PendingImageDeletionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "image_key", nullable = false, length = 256, unique = true)
    private String imageKey;

    @Column(name = "created_at", insertable = false, updatable = false, nullable = false)
    private Instant createdAt;

    public PendingImageDeletionEntity() {}

    public PendingImageDeletionEntity(String imageKey) {
        this.imageKey = imageKey;
    }

    public Long getId() {
        return id;
    }

    public String getImageKey() {
        return imageKey;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
