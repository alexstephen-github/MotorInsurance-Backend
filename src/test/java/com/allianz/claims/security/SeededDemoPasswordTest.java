package com.allianz.claims.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

class SeededDemoPasswordTest {

    @Test
    void seededDemoUsersMatchDocumentedPassword() {
        String expectedPassword = "P@ssw0rd123!";
        String seededHash = "$2b$12$jXTvmNDLj19tu4/4xmCiee3d5X.DGY/GMd6TnodP7OnhmURvwPYR2";

        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

        assertThat(encoder.matches(expectedPassword, seededHash)).isTrue();
    }
}
