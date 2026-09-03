package com.example.opencourt.sportscenters.courts.persistence;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import jakarta.persistence.*;
import org.hibernate.Hibernate;

import java.util.UUID;

@Entity
@Table(
        name = "photos",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "unique_court_id_and_position",
                        columnNames = {"court_id", "position"}
                )
        }
)
public class PhotoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "court_id", nullable = false)
    private CourtEntity court;

    @Column(name = "name", nullable = false, length = 256, unique = true)
    private String name;

    @Column(name = "mime_type", nullable = false, length = 32)
    private String mimeType;

    @Column(name = "size_bytes", nullable = false)
    private Long sizeBytes;

    @Column(name = "position", nullable = false)
    private Short position;

    public PhotoEntity() {}

    public PhotoEntity(CourtEntity court, String name, String mimeType, Long sizeBytes, Short position) {
        this.court = court;
        this.name = name;
        this.mimeType = mimeType;
        this.sizeBytes = sizeBytes;
        this.position = position;
    }

    public UUID getId() {
        return id;
    }

    public CourtEntity getCourt() {
        return court;
    }

    public String getName() {
        return name;
    }

    public String getMimeType() {
        return mimeType;
    }

    public Long getSizeBytes() {
        return sizeBytes;
    }

    public Short getPosition() {
        return position;
    }

    public void setCourt(CourtEntity court) {
        this.court = court;
    }
}
