package com.example.opencourt.sportscenters.controller.request.create;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CreateSportsCenterRequest (
    @NotNull(message = "Name of center must not be null")
    @NotBlank(message = "Name of center must not be blank")
    @Size(max = 256, message = "Name of center must not be longer than 256 characters")
    String name,

    @NotNull(message = "City of center must not be null")
    @NotBlank(message = "City of center must not be blank")
    @Size(max = 32, message = "City of center must not be longer than 32 characters")
    String city,

    @NotNull(message = "Address of center must not be null")
    @NotBlank(message = "Address of center must not be blank")
    @Size(max = 256, message = "Address of center must not be longer than 256 characters")
    String address,

    @NotNull(message = "Week schedule must not be null")
    @Valid
    List<@NotNull(message = "Create day schedule request must not be null") CreateDayScheduleRequest> weekSchedule,

    @NotNull(message = "Phone of center must not be null")
    @Pattern(regexp = "\\+7\\d{10}", message = "Phone must be like +7XXXXXXXXXX")
    String phone,

    @NotNull(message = "List of courts must not be null")
    @Valid
    List<@NotNull(message = "Create court request must not be null") CreateCourtRequest> courts
) {
    @Override
    public List<CreateDayScheduleRequest> weekSchedule() {
        return List.copyOf(weekSchedule);
    }

    @Override
    public List<CreateCourtRequest> courts() {
        return List.copyOf(courts);
    }
}
