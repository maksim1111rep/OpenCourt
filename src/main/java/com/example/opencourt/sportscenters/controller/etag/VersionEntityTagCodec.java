package com.example.opencourt.sportscenters.controller.etag;

import org.springframework.stereotype.Component;

@Component
public class VersionEntityTagCodec {

    private static final String ENTITY_TAG_PATTERN = "\"(0|[1-9]\\d*)\"";

    public String formatVersion(long version) {
        if (version < 0) {
            throw new IllegalArgumentException("Version must not be negative");
        }
        return String.format("\"%d\"", version);
    }

    public Long parseVersion(String entityTag) {
        if (entityTag == null) {
            return null;
        }
        if (!entityTag.matches(ENTITY_TAG_PATTERN)) {
            throw new InvalidEntityTagException();
        }

        String version = entityTag.substring(1, entityTag.length() - 1);
        try {
            return Long.parseLong(version);
        } catch (NumberFormatException exception) {
            throw new InvalidEntityTagException();
        }
    }
}
