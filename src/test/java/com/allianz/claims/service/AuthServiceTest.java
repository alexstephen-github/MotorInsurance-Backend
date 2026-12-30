package com.allianz.claims.service;

import com.allianz.claims.api.dto.request.LoginRequest;
import com.allianz.claims.api.dto.response.LoginResponse;
import com.allianz.claims.api.dto.response.UserProfileResponse;
import com.allianz.claims.domain.entity.User;
import com.allianz.claims.domain.enums.UserRole;
import com.allianz.claims.repository.UserRepository;
import com.allianz.claims.security.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private JwtUtil jwtUtil;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private AuthService authService;

    private User testUser;
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        testUser = User.builder()
                .id(userId)
                .email("test@example.com")
                .passwordHash("hashed")
                .role(UserRole.POLICYHOLDER)
                .displayName("Test User")
                .createdAt(OffsetDateTime.now())
                .build();
    }

    @Test
    void testLogin_ValidCredentials_ReturnsToken() {
        LoginRequest request = new LoginRequest("test@example.com", "P@ssw0rd123!");
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenReturn(new UsernamePasswordAuthenticationToken("test@example.com", null));
        when(userRepository.findByEmail("test@example.com")).thenReturn(Optional.of(testUser));
        when(jwtUtil.generateToken(userId, "test@example.com", "POLICYHOLDER")).thenReturn("jwt-token");

        LoginResponse response = authService.login(request);

        assertThat(response).isNotNull();
        assertThat(response.token()).isEqualTo("jwt-token");
        assertThat(response.role()).isEqualTo("POLICYHOLDER");
        assertThat(response.userId()).isEqualTo(userId);
        assertThat(response.displayName()).isEqualTo("Test User");
    }

    @Test
    void testLogin_InvalidCredentials_ThrowsBadCredentialsException() {
        LoginRequest request = new LoginRequest("test@example.com", "wrong-password");
        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void testGetCurrentUserProfile_ReturnsCorrectProfile() {
        UserProfileResponse profile = authService.getCurrentUserProfile(testUser);

        assertThat(profile).isNotNull();
        assertThat(profile.userId()).isEqualTo(userId);
        assertThat(profile.email()).isEqualTo("test@example.com");
        assertThat(profile.displayName()).isEqualTo("Test User");
        assertThat(profile.role()).isEqualTo("POLICYHOLDER");
    }
}
