package com.example.opencourt.sportscenters.controller.request.update;

import com.example.opencourt.sportscenters.controller.PatchField;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class PatchSportsCenterRequest {

    private PatchField<
            @NotNull(message = "Name of center must not be null")
            @NotBlank(message = "Name of center must not be blank")
            @Size(max = 256, message = "Name of center must not be longer than 256 characters")
                    String> name = PatchField.empty();

    private PatchField<
            @NotNull(message = "City of center must not be null")
            @NotBlank(message = "City of center must not be blank")
            @Size(max = 32, message = "City of center must not be longer than 32 characters")
                    String> city = PatchField.empty();

    private PatchField<
            @NotNull(message = "Address of center must not be null")
            @NotBlank(message = "Address of center must not be blank")
            @Size(max = 256, message = "Address of center must not be longer than 256 characters")
                    String> address = PatchField.empty();

    private PatchField<@NotNull(message = "List of patched day of weeks must not be null") List<
            @NotNull(message = "Update day schedule request must not be null")
            @Valid UpdateDayScheduleRequest>> weekSchedule = PatchField.empty();

    private PatchField<
            @NotNull(message = "Phone of center must not be null")
            @Pattern(regexp = "\\+7\\d{10}", message = "Phone must be like +7XXXXXXXXXX")
                    String> phone = PatchField.empty();

    private PatchField<
            @NotNull(message = "Patch courts request must not be null")
            @Valid PatchCourtsRequest> courts = PatchField.empty();

    public PatchField<String> getName() {
        return name;
    }

    public PatchField<String> getCity() {
        return city;
    }

    public PatchField<String> getAddress() {
        return address;
    }

    public PatchField<List<UpdateDayScheduleRequest>> getWeekSchedule() {
        return weekSchedule;
    }

    public PatchField<String> getPhone() {
        return phone;
    }

    public PatchField<PatchCourtsRequest> getCourts() {
        return courts;
    }

    public void setName(String name) {
        this.name = PatchField.of(name);
    }

    public void setCity(String city) {
        this.city = PatchField.of(city);
    }

    public void setAddress(String address) {
        this.address = PatchField.of(address);
    }

    public void setWeekSchedule(List<UpdateDayScheduleRequest> weekSchedule) {
        this.weekSchedule = PatchField.of(copyIfNotNull(weekSchedule));
    }

    public void setPhone(String phone) {
        this.phone = PatchField.of(phone);
    }

    public void setCourts(PatchCourtsRequest courts) {
        this.courts = PatchField.of(courts);
    }

    @AssertTrue(message = "Patch request must contain at least one change")
    public boolean hasChanges() {
        if (name.isPresent() || city.isPresent() || address.isPresent() || phone.isPresent()) {
            return true;
        }
        if (weekSchedule.isPresent()) {
            List<UpdateDayScheduleRequest> schedule = weekSchedule.getValue();
            if (schedule == null || !schedule.isEmpty()) {
                return true;
            }
        }
        if (courts.isPresent()) {
            PatchCourtsRequest courtsRequest = courts.getValue();
            if (courtsRequest == null) {
                return true;
            }
            if (courtsRequest.getCreate() == null || courtsRequest.getUpdate() == null ||
                    courtsRequest.getDelete() == null) {
                return true;
            }
            return !courtsRequest.getCreate().isEmpty() || !courtsRequest.getUpdate().isEmpty() ||
                    !courtsRequest.getDelete().isEmpty();
        }
        return false;
    }

    private static <T> List<T> copyIfNotNull(List<T> source) {
        return source == null ? null : Collections.unmodifiableList(new ArrayList<>(source));
    }
}
