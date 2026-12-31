package com.oneeone.intent.security;

import com.oneeone.intent.user.Role;
import com.oneeone.intent.user.User;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtServiceTest {
    private static final String VALID_SECRET =
            "unit-test-secret-key-with-at-least-32-bytes-0123456789";

    @Test
    void blankSecretFailsFast() {
        assertThrows(IllegalStateException.class, () -> new JwtService("", 3600000));
        assertThrows(IllegalStateException.class, () -> new JwtService("   ", 3600000));
    }

    @Test
    void legacyPublicPlaceholderSecretFailsFast() {
        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> new JwtService(JwtService.LEGACY_PUBLIC_SECRET, 3600000));
        assertTrue(exception.getMessage().contains("轮换"));    }

    @Test
    void shortSecretFailsFast() {
        assertThrows(IllegalStateException.class, () -> new JwtService("too-short", 3600000));
    }

    @Test
    void validSecretGeneratesParsableToken() {
        JwtService jwtService = new JwtService(VALID_SECRET, 3600000);
        User user = new User("alice", "irrelevant", Role.USER);

        String token = jwtService.generateToken(user);

        assertEquals("alice", jwtService.extractUsername(token));
        assertEquals(true, jwtService.isValid(token, user));
    }
}
