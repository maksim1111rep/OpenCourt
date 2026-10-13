package com.example.opencourt.sportscenters.persistence;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "pending_image_upload")
public class PendingImageUploadEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "loading_image_key", nullable = false, length = 256, unique = true)
    private String loadingImageKey;

    @Column(name = "created_at", insertable = false, updatable = false, nullable = false)
    private Instant createdAt;

    public PendingImageUploadEntity() {}

    public PendingImageUploadEntity(String loadingImageKey) {
        this.loadingImageKey = loadingImageKey;
    }

    public String getLoadingImageKey() {
        return loadingImageKey;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Integer getId() {
        return id;
    }
}
