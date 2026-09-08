package com.example.opencourt.sportscenters.validation;

import org.apache.tika.Tika;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
public class ImageBytesValidator {
    private static final Tika TIKA = new Tika();

    private static final Set<String> ALLOWED_TYPES = Set.of(
            "image/png",
            "image/jpeg",
            "image/webp"
    );

    public String validate(byte[] bytes) {
        String type = TIKA.detect(bytes);
        if (!ALLOWED_TYPES.contains(type)) {
            throw new IllegalArgumentException(String.format("Unsupported file type: %s", type));
        }
        return type;
    }
}
