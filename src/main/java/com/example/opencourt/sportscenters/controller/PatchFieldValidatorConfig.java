package com.example.opencourt.sportscenters.controller;

import org.springframework.boot.validation.autoconfigure.ValidationConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class PatchFieldValidatorConfig {

    @Bean
    public ValidationConfigurationCustomizer customValueExtractorCustomizer(
            PatchFieldValueExtractor patchFieldValueExtractor) {
        return (configuration) -> {configuration.addValueExtractor(patchFieldValueExtractor);};
    }
}
