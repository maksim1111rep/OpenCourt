package com.example.opencourt.sportscenters.courts.persistence;

import com.example.opencourt.sportscenters.courts.model.CourtConfiguration;
import com.example.opencourt.sportscenters.courts.model.CourtMarking;
import com.example.opencourt.sportscenters.courts.model.CourtMaterial;
import com.example.opencourt.sportscenters.courts.model.CourtType;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import jakarta.persistence.*;
import org.hibernate.Hibernate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(
        name = "courts",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "unique_sports_center_id_and_court_position",
                        columnNames = {"sports_center_id", "position"}
                )
        }
)
public class CourtEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sports_center_id", nullable = false)
    private SportsCenterEntity sportsCenter;

    @Column(name = "name", nullable = false, length = 256)
    private String name;

    @Column(name = "position", nullable = false)
    private Short position;

    @Column(name = "court_type", length = 15)
    @Enumerated(EnumType.STRING)
    private CourtType courtType;

    @Column(name = "court_configuration", length = 9)
    @Enumerated(EnumType.STRING)
    private CourtConfiguration courtConfiguration;

    @Column(name = "court_material", length = 9)
    @Enumerated(EnumType.STRING)
    private CourtMaterial courtMaterial;

    @Column(name = "court_lighting")
    private Boolean courtLighting;

    @Column(name = "court_hoop_height_cm")
    private Short courtHoopHeightCm;

    @Column(name = "court_marking", length = 15)
    @Enumerated(EnumType.STRING)
    private CourtMarking courtMarking;

    @OneToMany(
            mappedBy = "court",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    private List<PhotoEntity> photos = new ArrayList<>();

    public CourtEntity() {}

    public CourtEntity(SportsCenterEntity sportsCenter, String name, Short position, CourtType courtType,
                       CourtConfiguration courtConfiguration, CourtMaterial courtMaterial, Boolean courtLighting,
                       Short courtHoopHeightCm, CourtMarking courtMarking) {
        this.sportsCenter = sportsCenter;
        this.name = name;
        this.position = position;
        this.courtType = courtType;
        this.courtConfiguration = courtConfiguration;
        this.courtMaterial = courtMaterial;
        this.courtLighting = courtLighting;
        this.courtHoopHeightCm = courtHoopHeightCm;
        this.courtMarking = courtMarking;
    }

    public UUID getId() {
        return id;
    }

    public SportsCenterEntity getSportsCenter() {
        return sportsCenter;
    }

    public String getName() {
        return name;
    }

    public Short getPosition() {
        return position;
    }

    public CourtType getCourtType() {
        return courtType;
    }

    public CourtConfiguration getCourtConfiguration() {
        return courtConfiguration;
    }

    public CourtMaterial getCourtMaterial() {
        return courtMaterial;
    }

    public Boolean getCourtLighting() {
        return courtLighting;
    }

    public Short getCourtHoopHeightCm() {
        return courtHoopHeightCm;
    }

    public CourtMarking getCourtMarking() {
        return courtMarking;
    }

    public List<PhotoEntity> getPhotos() {
        return List.copyOf(photos);
    }

    public void setSportsCenter(SportsCenterEntity sportsCenter) {
        this.sportsCenter = sportsCenter;
    }

    public void addPhoto(PhotoEntity photo) {
        photos.add(photo);
        photo.setCourt(this);
    }
}
