package com.example.opencourt.storage.s3;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;

@ConfigurationProperties(prefix = "storage.s3")
public record S3Properties (
        String region,
        URI endpoint,
        String bucket
) {}
