package com.example.opencourt.sportscenters.controller;

import com.example.opencourt.sportscenters.courts.model.CourtConfiguration;
import com.example.opencourt.sportscenters.courts.model.CourtMarking;
import com.example.opencourt.sportscenters.courts.model.CourtMaterial;
import com.example.opencourt.sportscenters.courts.model.CourtType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.util.List;

public record CreateCourtRequest (
    @NotNull(message = "Name must not be null")
    @NotBlank(message = "Name must not be blank")
    @Size(max = 256, message = "Name must not be longer than 256 characters")
    String name,

    @NotNull(message = "Position must not be null")
    @Min(value = 1, message = "Position must be at least 1")
    @Max(value = 20, message = "Position must must not exceed 20")
    Short position,

    CourtType type,

    CourtConfiguration configuration,

    CourtMaterial material,

    Boolean lighting,

    @Min(value = 100, message = "Height of hoop must be at least 100")
    @Max(value = 500, message = "Height must must not exceed 500")
    Short height,

    CourtMarking marking,

    @NotNull
    @Valid
    List<@NotNull(message = "Create photo request must not be null") CreatePhotoRequest> photos
) {
    @Override
    public List<CreatePhotoRequest> photos() {
        return List.copyOf(photos);
    }
}