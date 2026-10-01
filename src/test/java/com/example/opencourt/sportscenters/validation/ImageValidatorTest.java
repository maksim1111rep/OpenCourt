package com.example.opencourt.sportscenters.validation;

import com.example.opencourt.storage.ImageProperties;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.util.unit.DataSize;
import org.springframework.util.unit.DataUnit;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

public class ImageValidatorTest {
    private static final DataSize MAX_FILE_SIZE = DataSize.ofMegabytes(5);

    private final ImageValidator imageValidator = new ImageValidator(new ImageProperties(MAX_FILE_SIZE));

    @Test
    public void shouldReturnPngMimeTypeWhenPngBytesProvided() throws IOException {
        Resource resource = new ClassPathResource("images/image_bytes_validator_test.png");
        byte[] imageBytes = resource.getContentAsByteArray();
        String expectedMimeType = "image/png";

        assertEquals(expectedMimeType, imageValidator.validate(imageBytes));
    }

    @Test
    public void shouldReturnJpegMimeTypeWhenJpgBytesProvided() throws IOException {
        Resource resource = new ClassPathResource("images/image_bytes_validator_test.jpg");
        byte[] imageBytes = resource.getContentAsByteArray();
        String expectedMimeType = "image/jpeg";

        assertEquals(expectedMimeType, imageValidator.validate(imageBytes));
    }

    @Test
    public void shouldReturnWebpMimeTypeWhenWebpBytesProvided() throws IOException {
        Resource resource = new ClassPathResource("images/image_bytes_validator_test.webp");
        byte[] imageBytes = resource.getContentAsByteArray();
        String expectedMimeType = "image/webp";

        assertEquals(expectedMimeType, imageValidator.validate(imageBytes));
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenTxtBytesProvided() throws IOException {
        Resource resource = new ClassPathResource("text/image_bytes_validator_test.txt");
        byte[] textBytes = resource.getContentAsByteArray();
        String expectedMessage = "Unsupported file type: text/plain";

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> imageValidator.validate(textBytes));

        assertEquals(expectedMessage, exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenNullBytesProvided() {
        String expectedMessage = "Image should not be null";

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> imageValidator.validate(null));

        assertEquals(expectedMessage, exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenEmptyBytesProvided() {
        byte[] emptyBytes = new byte[0];
        String expectedMessage = "Image should not be empty";

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> imageValidator.validate(emptyBytes));

        assertEquals(expectedMessage, exception.getMessage());
    }

    @Test
    public void shouldValidateWhenFileSizeEqualsLimit() throws IOException {
        Resource resource = new ClassPathResource("images/image_bytes_validator_test.png");
        byte[] imageBytes = resource.getContentAsByteArray();
        String expectedMimeType = "image/png";
        ImageValidator localImageValidator = new ImageValidator(
                new ImageProperties(DataSize.of(imageBytes.length, DataUnit.BYTES)));

        String mimeType = assertDoesNotThrow(() -> localImageValidator.validate(imageBytes));
        assertEquals(expectedMimeType, mimeType);
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenFileSizeExceedsLimit() {
        byte[] oversizedImageBytes = new byte[Math.toIntExact(MAX_FILE_SIZE.toBytes() + 1)];
        String expectedMessage = String.format(
                "The file size should not be more than %s MB",  MAX_FILE_SIZE.toMegabytes());

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> imageValidator.validate(oversizedImageBytes));

        assertEquals(expectedMessage, exception.getMessage());
    }

    @Test
    public void shouldThrowIllegalArgumentExceptionWhenFileSizeExceedsCustomLimit() {
        DataSize localMaxFileSize = DataSize.of(1, DataUnit.MEGABYTES);
        byte[] oversizedImageBytes = new byte[(int) localMaxFileSize.toBytes() + 1];
        ImageValidator localImageValidator = new ImageValidator(new ImageProperties(localMaxFileSize));
        String expectedMessage = String.format(
                "The file size should not be more than %s MB",  localMaxFileSize.toMegabytes());

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> localImageValidator.validate(oversizedImageBytes));

        assertEquals(expectedMessage, exception.getMessage());
    }
}
