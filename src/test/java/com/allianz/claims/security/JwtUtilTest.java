package com.allianz.claims.security;

import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtUtilTest {

    private JwtUtil jwtUtil;
    private final UUID userId = UUID.randomUUID();
    private final String email = "user@example.com";
    private final String role = "POLICYHOLDER";

    @BeforeEach
    void setUp() {
        // 44-char secret → at least 32 bytes for HMAC-SHA256
        jwtUtil = new JwtUtil("test-secret-key-for-unit-testing-purposes-long", 1L);
    }

    @Test
    void testGenerateToken_ReturnsNonBlankToken() {
        String token = jwtUtil.generateToken(userId, email, role);
        assertThat(token).isNotBlank();
    }

    @Test
    void testIsTokenValid_ValidToken_ReturnsTrue() {
        String token = jwtUtil.generateToken(userId, email, role);
        assertThat(jwtUtil.isTokenValid(token)).isTrue();
    }

    @Test
    void testIsTokenValid_TamperedToken_ReturnsFalse() {
        String token = jwtUtil.generateToken(userId, email, role);
        String tampered = token.substring(0, token.length() - 5) + "XXXXX";
        assertThat(jwtUtil.isTokenValid(tampered)).isFalse();
    }

    @Test
    void testIsTokenValid_RandomString_ReturnsFalse() {
        assertThat(jwtUtil.isTokenValid("not.a.jwt")).isFalse();
    }

    @Test
    void testGetUserIdFromToken_ReturnsCorrectId() {
        String token = jwtUtil.generateToken(userId, email, role);
        assertThat(jwtUtil.getUserIdFromToken(token)).isEqualTo(userId.toString());
    }

    @Test
    void testGetEmailFromToken_ReturnsCorrectEmail() {
        String token = jwtUtil.generateToken(userId, email, role);
        assertThat(jwtUtil.getEmailFromToken(token)).isEqualTo(email);
    }

    @Test
    void testParseToken_InvalidToken_ThrowsJwtException() {
        assertThatThrownBy(() -> jwtUtil.parseToken("bad.token.value"))
                .isInstanceOf(JwtException.class);
    }
}
