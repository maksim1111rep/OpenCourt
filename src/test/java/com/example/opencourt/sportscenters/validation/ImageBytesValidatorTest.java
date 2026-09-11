package com.example.opencourt.sportscenters.validation;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class ImageBytesValidatorTest {
    private final ImageBytesValidator imageBytesValidator = new ImageBytesValidator();

    @Test
    public void shouldReturnPngMimeTypeWhenPngBytesProvided() throws IOException {
        Resource resource = new ClassPathResource("images/image_bytes_validator_test.png");
        byte[] imageBytes = resource.getContentAsByteArray();

        assertEquals("image/png", imageBytesValidator.validate(imageBytes));
    }

    @Test
    public void shouldReturnJpegMimeTypeWhenJpgBytesProvided() throws IOException {
        Resource resource = new ClassPathResource("images/image_bytes_validator_test.jpg");
        byte[] imageBytes = resource.getContentAsByteArray();

        assertEquals("image/jpeg", imageBytesValidator.validate(imageBytes));
    }

    @Test
    public void shouldReturnWebpMimeTypeWhenWebpBytesProvided() throws IOException {
        Resource resource = new ClassPathResource("images/image_bytes_validator_test.webp");
        byte[] imageBytes = resource.getContentAsByteArray();

        assertEquals("image/webp", imageBytesValidator.validate(imageBytes));
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenTxtBytesProvided() throws IOException {
        Resource resource = new ClassPathResource("text/image_bytes_validator_test.txt");
        byte[] textBytes = resource.getContentAsByteArray();

        assertThrows(IllegalArgumentException.class, () -> imageBytesValidator.validate(textBytes));
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenEmptyBytesProvided() {
        byte[] emptyBytes = new byte[0];

        assertThrows(IllegalArgumentException.class, () -> imageBytesValidator.validate(emptyBytes));
    }
}
