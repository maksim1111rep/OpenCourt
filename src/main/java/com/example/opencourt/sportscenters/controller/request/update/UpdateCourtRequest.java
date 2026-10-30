package com.example.opencourt.sportscenters.controller.request.update;

import com.example.opencourt.sportscenters.controller.PatchField;
import com.example.opencourt.sportscenters.model.CourtConfiguration;
import com.example.opencourt.sportscenters.model.CourtMarking;
import com.example.opencourt.sportscenters.model.CourtMaterial;
import com.example.opencourt.sportscenters.model.CourtType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.util.List;
import java.util.UUID;

public class UpdateCourtRequest {
    @NotNull(message = "ID must not be null")
    private UUID id;

    private PatchField<@NotNull(message = "Name must not be null")
    @NotBlank(message = "Name must not be blank")
    @Size(max = 256, message = "Name must not be longer than 256 characters") String> name = PatchField.empty();

    private PatchField<@NotNull(message = "Position must not be null")
    @Min(value = 1, message = "Position must be at least 1")
    @Max(value = 20, message = "Position must must not exceed 20") Short> position = PatchField.empty();

    private PatchField<CourtType> type = PatchField.empty();

    private PatchField<CourtConfiguration> configuration = PatchField.empty();

    private PatchField<CourtMaterial> material = PatchField.empty();

    private PatchField<Boolean> lighting = PatchField.empty();

    private PatchField<@Min(value = 100, message = "Height of hoop must be at least 100")
    @Max(value = 500, message = "Height must must not exceed 500") Short> height = PatchField.empty();

    private PatchField<CourtMarking> marking = PatchField.empty();

    private PatchField<@NotNull List<@NotNull @Valid PatchPhotoRequest>> photos = PatchField.empty();

    public UUID getId() {
        return id;
    }

    public PatchField<String> getName() {
        return name;
    }

    public PatchField<Short> getPosition() {
        return position;
    }

    public PatchField<CourtType> getType() {
        return type;
    }

    public PatchField<CourtConfiguration> getConfiguration() {
        return configuration;
    }

    public PatchField<CourtMaterial> getMaterial() {
        return material;
    }

    public PatchField<Boolean> getLighting() {
        return lighting;
    }

    public PatchField<Short> getHeight() {
        return height;
    }

    public PatchField<CourtMarking> getMarking() {
        return marking;
    }

    public PatchField<List<PatchPhotoRequest>> getPhotos() {
        return photos;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public void setName(String name) {
        this.name = PatchField.of(name);
    }

    public void setPosition(Short position) {
        this.position = PatchField.of(position);
    }

    public void setType(CourtType type) {
        this.type = PatchField.of(type);
    }

    public void setConfiguration(CourtConfiguration configuration) {
        this.configuration = PatchField.of(configuration);
    }

    public void setMaterial(CourtMaterial material) {
        this.material = PatchField.of(material);
    }

    public void setLighting(Boolean lighting) {
        this.lighting = PatchField.of(lighting);
    }

    public void setHeight(Short height) {
        this.height = PatchField.of(height);
    }

    public void setMarking(CourtMarking marking) {
        this.marking = PatchField.of(marking);
    }

    public void setPhotos(List<PatchPhotoRequest> photos) {
        this.photos = PatchField.of(photos);
    }
}
