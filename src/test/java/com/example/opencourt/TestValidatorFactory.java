package com.example.opencourt;

import com.example.opencourt.sportscenters.controller.PatchFieldValueExtractor;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

public final class TestValidatorFactory {
    private static final ValidatorFactory FACTORY = Validation.byDefaultProvider()
            .configure()
            .addValueExtractor(new PatchFieldValueExtractor())
            .buildValidatorFactory();

    private TestValidatorFactory() {}

    public static Validator getValidator() {
        return FACTORY.getValidator();
    }
}
