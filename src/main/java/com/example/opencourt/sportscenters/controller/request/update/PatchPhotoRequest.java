package com.example.opencourt.sportscenters.controller.request.update;

import com.example.opencourt.sportscenters.controller.PatchField;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public class PatchPhotoRequest {
    private PatchField<@NotNull(message = "Photo ID must not be null") UUID> id = PatchField.empty();

    private PatchField<@NotNull(message = "Temporary photo ID must not be null") UUID> tempId = PatchField.empty();

    @NotNull(message = "Position of photo must not be null")
    @Min(value = 1, message = "Position of photo must be at least 1")
    @Max(value = 9, message = "Position of photo must must not exceed 9")
    private Short position;

    public PatchField<UUID> getId() {
        return id;
    }

    public PatchField<UUID> getTempId() {
        return tempId;
    }

    public Short getPosition() {
        return position;
    }

    public void setId(UUID id) {
        this.id = PatchField.of(id);
    }

    public void setTempId(UUID tempId) {
        this.tempId = PatchField.of(tempId);
    }

    public void setPosition(Short position) {
        this.position = position;
    }

    @AssertTrue(message = "Exactly one of ID and Temporary ID must be present")
    public boolean isExactlyOneIdentifierSpecified() {
        return id.isPresent() != tempId.isPresent();
    }
}
