package com.example.opencourt.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

@ConfigurationProperties(prefix = "app.images")
public record ImageProperties (
        DataSize maxFileSize
) {}
