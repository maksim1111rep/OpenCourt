package com.example.opencourt.auth.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

public class RefreshTokenHasherTest {

    private final RefreshTokenHasher refreshTokenHasher = new RefreshTokenHasher();

    @Test
    public void shouldReturnSha256HexWhenHashingToken() {
        String token = "abc";
        String expectedHash = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";

        String hash = assertDoesNotThrow(() -> refreshTokenHasher.sha256(token));

        assertEquals(expectedHash, hash);
    }
}
