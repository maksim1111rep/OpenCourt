package com.example.opencourt.sportscenters.controller.request.update;

import com.example.opencourt.sportscenters.controller.request.create.CreateCourtRequest;
import com.example.opencourt.sportscenters.controller.request.create.CreatePhotoRequest;
import com.example.opencourt.sportscenters.model.CourtConfiguration;
import com.example.opencourt.sportscenters.model.CourtMarking;
import com.example.opencourt.sportscenters.model.CourtMaterial;
import com.example.opencourt.sportscenters.model.CourtType;
import com.example.opencourt.sportscenters.model.DayType;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.example.opencourt.cities.CityFixtures.moscowId;
import static com.example.opencourt.TestValidatorFactory.getValidator;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class PatchSportsCenterRequestTest {
    private final Validator validator = getValidator();

    @Test
    public void shouldPassValidationWhenFullPatchRequestIsValid() {
        PatchSportsCenterRequest request = createFullValidRequest();

        Set<ConstraintViolation<PatchSportsCenterRequest>> violations = validator.validate(request);

        assertTrue(violations.isEmpty());
    }

    @Test
    public void shouldFailValidationWhenRequestDoesNotContainChanges() {
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();

        Set<ConstraintViolation<PatchSportsCenterRequest>> violations = validator.validate(request);

        assertSingleViolation(violations, "Patch request must contain at least one change");
    }

    @Test
    public void shouldPassValidationWhenNameContainsChange() {
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setName("Center");

        Set<ConstraintViolation<PatchSportsCenterRequest>> violations = validator.validate(request);

        assertTrue(violations.isEmpty());
    }

    @Test
    public void shouldPassValidationWhenCityIdContainsChange() {
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setCityId(moscowId());

        Set<ConstraintViolation<PatchSportsCenterRequest>> violations = validator.validate(request);

        assertTrue(violations.isEmpty());
    }

    @Test
    public void shouldPassValidationWhenWeekScheduleContainsChange() {
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setWeekSchedule(List.of(createValidDayScheduleRequest()));

        Set<ConstraintViolation<PatchSportsCenterRequest>> violations = validator.validate(request);

        assertTrue(violations.isEmpty());
    }

    @Test
    public void shouldFailValidationWhenWeekScheduleIsEmptyAndNoOtherChangesExist() {
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setWeekSchedule(List.of());

        Set<ConstraintViolation<PatchSportsCenterRequest>> violations = validator.validate(request);

        assertSingleViolation(violations, "Patch request must contain at least one change");
    }

    @Test
    public void shouldPassValidationWhenCourtCreateListContainsChange() {
        PatchCourtsRequest courtsRequest = new PatchCourtsRequest();
        courtsRequest.setCreate(List.of(createValidCourtRequest()));
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setCourts(courtsRequest);

        Set<ConstraintViolation<PatchSportsCenterRequest>> violations = validator.validate(request);

        assertTrue(violations.isEmpty());
    }

    @Test
    public void shouldPassValidationWhenCourtUpdateListContainsChange() {
        PatchCourtsRequest courtsRequest = new PatchCourtsRequest();
        courtsRequest.setUpdate(List.of(createValidUpdateCourtRequest()));
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setCourts(courtsRequest);

        Set<ConstraintViolation<PatchSportsCenterRequest>> violations = validator.validate(request);

        assertTrue(violations.isEmpty());
    }

    @Test
    public void shouldPassValidationWhenCourtDeleteListContainsChange() {
        PatchCourtsRequest courtsRequest = new PatchCourtsRequest();
        courtsRequest.setDelete(List.of(UUID.randomUUID()));
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setCourts(courtsRequest);

        Set<ConstraintViolation<PatchSportsCenterRequest>> violations = validator.validate(request);

        assertTrue(violations.isEmpty());
    }

    @Test
    public void shouldFailValidationWhenCourtsRequestIsEmptyAndNoOtherChangesExist() {
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setCourts(new PatchCourtsRequest());

        Set<ConstraintViolation<PatchSportsCenterRequest>> violations = validator.validate(request);

        assertSingleViolation(violations, "Patch request must contain at least one change");
    }

    @Test
    public void shouldFailWithNameViolationsWhenNameChangeIsNull() {
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setName(null);

        Set<ConstraintViolation<PatchSportsCenterRequest>> violations = validator.validate(request);

        Set<String> violationMessages = violations.stream()
                .map(ConstraintViolation::getMessage)
                .collect(Collectors.toSet());
        assertEquals(2, violations.size());
        assertEquals(Set.of("Name of center must not be null", "Name of center must not be blank"), violationMessages);
    }

    @Test
    public void shouldFailWithCityIdViolationWhenCityIdChangeIsNull() {
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setCityId(null);

        Set<ConstraintViolation<PatchSportsCenterRequest>> violations = validator.validate(request);

        assertSingleViolation(violations, "City ID must not be null");
    }

    @Test
    public void shouldFailWithWeekScheduleViolationWhenWeekScheduleChangeIsNull() {
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setWeekSchedule(null);

        Set<ConstraintViolation<PatchSportsCenterRequest>> violations = validator.validate(request);

        assertSingleViolation(violations, "List of patched day of weeks must not be null");
    }

    @Test
    public void shouldFailWithCourtsViolationWhenCourtsChangeIsNull() {
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setCourts(null);

        Set<ConstraintViolation<PatchSportsCenterRequest>> violations = validator.validate(request);

        assertSingleViolation(violations, "Patch courts request must not be null");
    }

    @Test
    public void shouldFailWithCourtOperationListViolationWhenOperationListIsNull() {
        PatchCourtsRequest courtsRequest = new PatchCourtsRequest();
        courtsRequest.setCreate(null);
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setCourts(courtsRequest);

        Set<ConstraintViolation<PatchSportsCenterRequest>> violations = validator.validate(request);

        assertSingleViolation(violations, "List of courts to create must not be null");
    }

    @Test
    public void shouldValidateNestedDayScheduleRequest() {
        UpdateDayScheduleRequest invalidDayScheduleRequest =
                new UpdateDayScheduleRequest(null, DayType.DAY_OFF, List.of());
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setWeekSchedule(List.of(invalidDayScheduleRequest));

        Set<ConstraintViolation<PatchSportsCenterRequest>> violations = validator.validate(request);

        assertSingleViolation(violations, "Day of week must not be null");
    }

    @Test
    public void shouldValidateNestedUpdateCourtRequest() {
        PatchCourtsRequest courtsRequest = new PatchCourtsRequest();
        courtsRequest.setUpdate(List.of(new UpdateCourtRequest()));
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setCourts(courtsRequest);

        Set<ConstraintViolation<PatchSportsCenterRequest>> violations = validator.validate(request);

        assertSingleViolation(violations, "ID must not be null");
    }

    private static PatchSportsCenterRequest createFullValidRequest() {
        PatchSportsCenterRequest request = new PatchSportsCenterRequest();
        request.setName("Center");
        request.setCityId(moscowId());
        request.setAddress("Lenina 1");
        request.setWeekSchedule(List.of(createValidDayScheduleRequest()));
        request.setPhone("+79001234567");

        PatchCourtsRequest courtsRequest = new PatchCourtsRequest();
        courtsRequest.setCreate(List.of(createValidCourtRequest()));
        courtsRequest.setUpdate(List.of(createValidUpdateCourtRequest()));
        courtsRequest.setDelete(List.of(UUID.randomUUID()));
        request.setCourts(courtsRequest);
        return request;
    }

    private static UpdateDayScheduleRequest createValidDayScheduleRequest() {
        return new UpdateDayScheduleRequest(DayOfWeek.MONDAY, DayType.WORK_DAY,
                List.of(new UpdateTimeRangeRequest(LocalTime.of(9, 0), LocalTime.of(21, 0))));
    }

    private static CreateCourtRequest createValidCourtRequest() {
        return new CreateCourtRequest("Court 1", (short) 1, CourtType.INDOOR, CourtConfiguration.TWO_HOOPS,
                CourtMaterial.WOOD, true, (short) 305, CourtMarking.BASKETBALL_ONLY,
                List.of(new CreatePhotoRequest(UUID.randomUUID(), (short) 1)));
    }

    private static UpdateCourtRequest createValidUpdateCourtRequest() {
        PatchPhotoRequest photoRequest = new PatchPhotoRequest();
        photoRequest.setId(UUID.randomUUID());
        photoRequest.setPosition((short) 1);

        UpdateCourtRequest courtRequest = new UpdateCourtRequest();
        courtRequest.setId(UUID.randomUUID());
        courtRequest.setName("Court 2");
        courtRequest.setPosition((short) 2);
        courtRequest.setType(CourtType.OUTDOOR);
        courtRequest.setConfiguration(CourtConfiguration.ONE_HOOP);
        courtRequest.setMaterial(CourtMaterial.RUBBER);
        courtRequest.setLighting(false);
        courtRequest.setHeight((short) 300);
        courtRequest.setMarking(CourtMarking.MULTI_SPORT);
        courtRequest.setPhotos(List.of(photoRequest));
        return courtRequest;
    }

    private static void assertSingleViolation(Set<ConstraintViolation<PatchSportsCenterRequest>> violations,
            String expectedMessage) {
        assertEquals(1, violations.size());
        assertEquals(expectedMessage, violations.iterator().next().getMessage());
    }
}
