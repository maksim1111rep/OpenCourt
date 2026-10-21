package com.example.opencourt.sportscenters.controller.request.update;

import com.example.opencourt.sportscenters.controller.PatchField;
import com.example.opencourt.sportscenters.model.CourtConfiguration;
import com.example.opencourt.sportscenters.model.CourtMarking;
import com.example.opencourt.sportscenters.model.CourtMaterial;
import com.example.opencourt.sportscenters.model.CourtType;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public class UpdateCourtRequest {
    @NotNull(message = "ID must not be null")
    private UUID id;

    private PatchField<String> name = PatchField.empty();

    private PatchField<Short> position = PatchField.empty();

    private PatchField<CourtType> type = PatchField.empty();

    private PatchField<CourtConfiguration> configuration = PatchField.empty();

    private PatchField<CourtMaterial> material = PatchField.empty();

    private PatchField<Boolean> lighting = PatchField.empty();

    private PatchField<Short> height = PatchField.empty();

    private PatchField<CourtMarking> marking = PatchField.empty();

    private PatchField<List<PatchPhotoRequest>> photos = PatchField.empty();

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
