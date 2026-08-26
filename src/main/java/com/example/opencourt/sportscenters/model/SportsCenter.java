package com.example.opencourt.sportscenters.model;

import com.example.opencourt.sportscenters.courts.model.Court;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public record SportsCenter(
        Long id,

        String name,

        String city,

        String address,

        WeekSchedule weekSchedule,

        String phone,

        List<Court> courts
) {
    private static final Pattern PATTERN_PHONE = Pattern.compile("\\+7\\d{10}");

    public SportsCenter(Long id, String name, String city, String address, WeekSchedule weekSchedule,
                        String phone, List<Court> courts) {
        this.id = id;
        checkValidString(name, "Name");
        this.name = name;
        checkValidString(city, "City");
        this.city = city;
        checkValidString(address, "Address");
        this.address = address;
        checkValidWeekSchedule(weekSchedule);
        this.weekSchedule = weekSchedule;
        checkValidPhone(phone);
        this.phone = phone;
        checkValidListCourts(courts);
        this.courts = new ArrayList<>(courts);
    }

    public List<Court> courts() {
        return List.copyOf(courts);
    }

    private void checkValidString(String checkString, String stringName) {
        if (checkString == null) {
            throw new IllegalArgumentException(String.format("%s of center must not be null", stringName));
        }
        if (checkString.isBlank()) {
            throw new IllegalArgumentException(String.format("%s of center must not be blank", stringName));
        }
    }

    private void checkValidWeekSchedule(WeekSchedule checkWeekSchedule) {
        if (checkWeekSchedule == null) {
            throw new IllegalArgumentException("Week schedule must not be null");
        }
    }

    private void checkValidPhone(String checkPhone) {
        if (checkPhone == null) {
            throw new IllegalArgumentException("Phone must not be null");
        }
        if (!PATTERN_PHONE.matcher(checkPhone).matches()) {
            throw new IllegalArgumentException("Phone must be like +7XXXXXXXXXX");
        }
    }

    private void checkValidListCourts(List<Court> checkCourts) {
        if (checkCourts == null) {
            throw new IllegalArgumentException("List must not be null");
        }
        for (Court court : checkCourts) {
            if (court == null) {
                throw new IllegalArgumentException("Court in the list must not be null");
            }
        }
        HashSet<String> courtsNameSet = new HashSet<>();
        for (Court court : checkCourts) {
            String normalizedName = court.name().toLowerCase(Locale.ROOT).replace(" ", "");
            if (courtsNameSet.contains(normalizedName)) {
                throw new IllegalArgumentException("Name of courts must be unique for sports center");
            }
            courtsNameSet.add(normalizedName);
        }
    }
}
