package com.example.opencourt.sportscenters.controller;

import jakarta.validation.valueextraction.ExtractedValue;
import jakarta.validation.valueextraction.ValueExtractor;
import org.springframework.stereotype.Component;

@Component
public class PatchFieldValueExtractor implements ValueExtractor<PatchField<@ExtractedValue ?>> {

    @Override
    public void extractValues(PatchField<?> patchField, ValueReceiver valueReceiver) {
        if (patchField.isPresent()) {
            valueReceiver.value(null, patchField.getValue());
        }
    }
}
