package com.example.opencourt.sportscenters.controller;

import java.util.NoSuchElementException;

public class PatchField<T> {
    private boolean present;
    private T value;

    private PatchField() {}

    private PatchField(boolean present, T value) {
        this.present = present;
        this.value = value;
    }

    public static <T> PatchField<T> empty() {
        return new PatchField<>(false, null);
    }

    public static <T> PatchField<T> of(T value) {
        return new PatchField<>(true, value);
    }

    public boolean isPresent() {
        return present;
    }

    public boolean isEmpty() {
        return !present;
    }

    public T getValue() {
        if (!present) {
            throw new NoSuchElementException("Patch field is not present");
        }
        return value;
    }
}
