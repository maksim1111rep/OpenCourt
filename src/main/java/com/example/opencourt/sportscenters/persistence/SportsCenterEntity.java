package com.example.opencourt.sportscenters.persistence;

import com.example.opencourt.cities.persistence.CityEntity;
import jakarta.persistence.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "sports_center")
public class SportsCenterEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "name", nullable = false, length = 256)
    private String name;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "city_id", nullable = false)
    private CityEntity city;

    @Column(name = "address", nullable = false, length = 256)
    private String address;

    @Column(name = "phone", nullable = false, length = 12)
    private String phone;

    @Column(name = "approved", nullable = false)
    private boolean approved = false;

    @Column(name = "owner_id")
    private Long ownerId;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "sports_center_admin", joinColumns = @JoinColumn(name = "sports_center_id"))
    @Column(name = "user_id", nullable = false)
    private Set<Long> adminIds = new HashSet<>();

    @OneToMany(
            mappedBy = "sportsCenter",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    private List<DayScheduleEntity> weekSchedule = new ArrayList<>();

    @OneToMany(
            mappedBy = "sportsCenter",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    private List<CourtEntity> courts = new ArrayList<>();

    @Version
    private Long version;

    public SportsCenterEntity() {}

    public SportsCenterEntity(String name, CityEntity city, String address, String phone) {
        this.name = name;
        this.city = city;
        this.address = address;
        this.phone = phone;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public CityEntity getCity() {
        return city;
    }

    public String getAddress() {
        return address;
    }

    public String getPhone() {
        return phone;
    }

    public boolean isApproved() {
        return approved;
    }

    public Long getOwnerId() {
        return ownerId;
    }

    public void setOwnerId(Long ownerId) {
        this.ownerId = ownerId;
    }

    public Set<Long> getAdminIds() {
        return Set.copyOf(adminIds);
    }

    public void addAdmin(Long userId) {
        adminIds.add(userId);
    }

    public void removeAdmin(Long userId) {
        adminIds.remove(userId);
    }

    public List<DayScheduleEntity> getWeekSchedule() {
        return List.copyOf(weekSchedule);
    }

    public List<CourtEntity> getCourts() {
        return List.copyOf(courts);
    }

    public Long getVersion() {
        return version;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setCity(CityEntity city) {
        this.city = city;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public void approve() {
        approved = true;
    }

    public void addDaySchedule(DayScheduleEntity daySchedule) {
        weekSchedule.add(daySchedule);
        daySchedule.setSportsCenter(this);
    }

    public void removeDaySchedule(DayScheduleEntity daySchedule) {
        if (weekSchedule.remove(daySchedule)) {
            daySchedule.setSportsCenter(null);
        }
    }

    public void addCourt(CourtEntity court) {
        courts.add(court);
        court.setSportsCenter(this);
    }

    public void removeCourt(CourtEntity court) {
        if (courts.remove(court)) {
            court.setSportsCenter(null);
        }
    }
}
