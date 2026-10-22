package com.example.opencourt.sportscenters.controller.etag;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class VersionEntityTagCodecTest {

    private final VersionEntityTagCodec entityTagCodec = new VersionEntityTagCodec();

    @ParameterizedTest
    @MethodSource("provideVersionsAndEntityTags")
    public void shouldFormatVersionAsStrongEntityTag(long version, String expectedEntityTag) {

        String entityTag = entityTagCodec.formatVersion(version);

        assertEquals(expectedEntityTag, entityTag);
    }

    @Test
    public void shouldRejectNegativeVersionWhenFormatting() {
        long version = -1L;

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> entityTagCodec.formatVersion(version));

        assertEquals("Version must not be negative", exception.getMessage());
    }

    @ParameterizedTest
    @MethodSource("provideVersionsAndEntityTags")
    public void shouldParseStrongEntityTag(long expectedVersion, String entityTag) {
        Long version = entityTagCodec.parseVersion(entityTag);

        assertEquals(expectedVersion, version);
    }

    @Test
    public void shouldReturnNullWhenEntityTagIsAbsent() {
        assertNull(entityTagCodec.parseVersion(null));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "12",
            "\"\"",
            "\"-1\"",
            "\"+1\"",
            "\"01\"",
            "W/\"12\"",
            "*",
            "\"11\", \"12\"",
            " \"12\" ",
            "\"9223372036854775808\""
    })
    public void shouldRejectInvalidEntityTag(String entityTag) {
        InvalidEntityTagException exception = assertThrows(
                InvalidEntityTagException.class,
                () -> entityTagCodec.parseVersion(entityTag));

        assertEquals("Entity tag must contain one quoted non-negative version", exception.getMessage());
    }

    private static Stream<Arguments> provideVersionsAndEntityTags() {
        return Stream.of(
                Arguments.of(0L, "\"0\""),
                Arguments.of(5L, "\"5\""),
                Arguments.of(Long.MAX_VALUE, "\"9223372036854775807\"")
        );
    }
}
