package com.example.opencourt.sportscenters.validation;

import com.example.opencourt.storage.ImageProperties;
import org.apache.tika.Tika;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;

import java.util.Set;

@Component
@EnableConfigurationProperties(ImageProperties.class)
public class ImageValidator {

    private final DataSize MAX_FILE_SIZE;
    private static final Tika TIKA = new Tika();
    private static final Set<String> ALLOWED_TYPES = Set.of(
            "image/png",
            "image/jpeg",
            "image/webp"
    );

    public ImageValidator(ImageProperties imageProperties) {
        this.MAX_FILE_SIZE = imageProperties.maxFileSize();
    }

    public String validate(byte[] bytes) {
        if (bytes == null) {
            throw new IllegalArgumentException("Image should not be null");
        }
        if (bytes.length == 0) {
            throw new IllegalArgumentException("Image should not be empty");
        }
        if (bytes.length > MAX_FILE_SIZE.toBytes()) {
            throw new IllegalArgumentException(String.format(
                    "The file size should not be more than %d MB", MAX_FILE_SIZE.toMegabytes()));
        }
        String type = TIKA.detect(bytes);
        if (!ALLOWED_TYPES.contains(type)) {
            throw new IllegalArgumentException(String.format("Unsupported file type: %s", type));
        }
        return type;
    }
}
