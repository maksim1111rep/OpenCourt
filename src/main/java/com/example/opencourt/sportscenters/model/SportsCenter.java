package com.example.opencourt.sportscenters.model;

import com.example.opencourt.cities.model.City;

import java.util.*;
import java.util.regex.Pattern;

public record SportsCenter(
        UUID id,

        Long version,

        boolean approved,

        Long ownerId,

        String name,

        City city,

        String address,

        WeekSchedule weekSchedule,

        String phone,

        List<Court> courts
) {
    private static final int MAX_NAME_LENGTH = 256;
    private static final int MAX_ADDRESS_LENGTH = 256;
    private static final int MAX_COURTS = 20;
    private static final Pattern PATTERN_PHONE = Pattern.compile("\\+7\\d{10}");

    public SportsCenter(UUID id, Long version, boolean approved, Long ownerId, String name, City city, String address,
                        WeekSchedule weekSchedule, String phone, List<Court> courts) {
        this.id = id;
        this.version = version;
        this.approved = approved;
        this.ownerId = ownerId;
        checkValidString(name, "Name", MAX_NAME_LENGTH);
        this.name = name;
        checkValidCity(city);
        this.city = city;
        checkValidString(address, "Address", MAX_ADDRESS_LENGTH);
        this.address = address;
        checkValidWeekSchedule(weekSchedule);
        this.weekSchedule = weekSchedule;
        checkValidPhone(phone);
        this.phone = phone;
        checkValidListCourts(courts);
        this.courts = new ArrayList<>(courts);
        this.courts.sort(Comparator.comparing(Court::position));
    }

    public List<Court> courts() {
        return List.copyOf(courts);
    }

    private void checkValidString(String checkString, String stringName, int maxLength) {
        if (checkString == null) {
            throw new IllegalArgumentException(String.format("%s of center must not be null", stringName));
        }
        if (checkString.isBlank()) {
            throw new IllegalArgumentException(String.format("%s of center must not be blank", stringName));
        }
        if (checkString.length() > maxLength) {
            throw new IllegalArgumentException(
                    String.format("%s of center must not be longer than %d characters", stringName, maxLength));
        }
    }

    private void checkValidCity(City checkCity) {
        if (checkCity == null) {
            throw new IllegalArgumentException("City of center must not be null");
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
        if (checkCourts.size() > MAX_COURTS) {
            throw new IllegalArgumentException("The number of courts should not exceed 20");
        }
        HashSet<String> courtsNameSet = new HashSet<>();
        for (Court court : checkCourts) {
            String normalizedName = court.name().toLowerCase(Locale.ROOT).replace(" ", "");
            if (courtsNameSet.contains(normalizedName)) {
                throw new IllegalArgumentException("Name of courts must be unique for sports center");
            }
            courtsNameSet.add(normalizedName);
        }
        HashSet<Short> positions = new HashSet<>();
        for (Court court : checkCourts) {
            if (!positions.add(court.position())) {
                throw new IllegalArgumentException("Court positions must be unique for sports center");
            }
        }
        for (short position = 1; position <= checkCourts.size(); position++) {
            if (!positions.contains(position)) {
                throw new IllegalArgumentException("Court positions must be continuous starting from 1");
            }
        }
    }
}
