package com.example.opencourt.sportscenters.persistence;

import com.example.opencourt.sportscenters.model.DayType;
import jakarta.persistence.*;
import org.hibernate.Hibernate;

import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(
        name = "day_schedule",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "unique_sports_center_id_and_day_of_week",
                        columnNames = {"sports_center_id", "day_of_week"}
                )
        }
)
public class DayScheduleEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sports_center_id", nullable = false)
    private SportsCenterEntity sportsCenter;

    @Column(name = "day_of_week", nullable = false)
    @Enumerated(EnumType.STRING)
    private DayOfWeek dayOfWeek;

    @Column(name = "day_type", nullable = false)
    @Enumerated(EnumType.STRING)
    private DayType dayType;

    @OneToMany(
            mappedBy = "daySchedule",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    private List<TimeRangeEntity> timeRanges = new ArrayList<>();

    public DayScheduleEntity() {}

    public DayScheduleEntity(SportsCenterEntity sportsCenter, DayOfWeek dayOfWeek, DayType dayType) {
        this.sportsCenter = sportsCenter;
        this.dayOfWeek = dayOfWeek;
        this.dayType = dayType;
    }

    public UUID getId() {
        return id;
    }

    public SportsCenterEntity getSportsCenter() {
        return sportsCenter;
    }

    public DayOfWeek getDayOfWeek() {
        return dayOfWeek;
    }

    public DayType getDayType() {
        return dayType;
    }

    public List<TimeRangeEntity> getTimeRanges() {
        return List.copyOf(timeRanges);
    }

    public void setSportsCenter(SportsCenterEntity sportsCenter) {
        this.sportsCenter = sportsCenter;
    }

    public void addTimeRange(TimeRangeEntity timeRange) {
        timeRanges.add(timeRange);
        timeRange.setDaySchedule(this);
    }
}
