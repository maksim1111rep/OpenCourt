package com.example.opencourt.sportscenters.controller.request.update;

import com.example.opencourt.sportscenters.controller.request.create.CreateCourtRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public class PatchCourtsRequest {
    @Valid
    @NotNull(message = "List of courts to create must not be null")
    private List<@NotNull(message = "Create court request must not be null") CreateCourtRequest> create = List.of();

    @Valid
    @NotNull(message = "List of courts to update must not be null")
    private List<@NotNull(message = "Update court request must not be null") UpdateCourtRequest> update = List.of();

    @NotNull(message = "List of court IDs to delete must not be null")
    private List<@NotNull(message = "Court ID to delete must not be null") UUID> delete = List.of();

    public List<CreateCourtRequest> getCreate() {
        return create;
    }

    public void setCreate(List<CreateCourtRequest> create) {
        this.create = copyIfNotNull(create);
    }

    public List<UpdateCourtRequest> getUpdate() {
        return update;
    }

    public void setUpdate(List<UpdateCourtRequest> update) {
        this.update = copyIfNotNull(update);
    }

    public List<UUID> getDelete() {
        return delete;
    }

    public void setDelete(List<UUID> delete) {
        this.delete = copyIfNotNull(delete);
    }

    private static <T> List<T> copyIfNotNull(List<T> source) {
        return source == null ? null : Collections.unmodifiableList(new ArrayList<>(source));
    }
}
