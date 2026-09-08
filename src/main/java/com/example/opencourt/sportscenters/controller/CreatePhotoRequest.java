package com.example.opencourt.sportscenters.controller;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record CreatePhotoRequest(
    @NotNull(message = "Temporary ID of Photo must not be null")
    UUID tempId,

    @NotNull(message = "Position of photo must not be null")
    @Min(value = 1, message = "Position of photo must be at least 1")
    @Max(value = 9, message = "Position of photo must must not exceed 9")
    Short position
) { }