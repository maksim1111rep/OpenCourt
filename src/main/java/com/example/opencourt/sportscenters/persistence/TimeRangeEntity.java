package com.example.opencourt.sportscenters.persistence;

import jakarta.persistence.*;
import org.hibernate.Hibernate;

import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(name = "time_ranges")
public class TimeRangeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "work_day_id", nullable = false)
    private DayScheduleEntity daySchedule;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    public TimeRangeEntity() {}

    public TimeRangeEntity(DayScheduleEntity daySchedule, LocalTime startTime, LocalTime endTime) {
        this.daySchedule = daySchedule;
        this.startTime = startTime;
        this.endTime = endTime;
    }

    public UUID getId() {
        return id;
    }

    public DayScheduleEntity getDaySchedule() {
        return daySchedule;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public LocalTime getEndTime() {
        return endTime;
    }

    public void setDaySchedule(DayScheduleEntity daySchedule) {
        this.daySchedule = daySchedule;
    }
}
