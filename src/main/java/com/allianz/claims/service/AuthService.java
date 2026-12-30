package com.allianz.claims.service;

import com.allianz.claims.api.dto.request.LoginRequest;
import com.allianz.claims.api.dto.response.LoginResponse;
import com.allianz.claims.api.dto.response.UserProfileResponse;
import com.allianz.claims.domain.entity.User;
import com.allianz.claims.repository.UserRepository;
import com.allianz.claims.security.JwtUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final JwtUtil jwtUtil;
    private final UserRepository userRepository;

    public LoginResponse login(LoginRequest request) {
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            request.email().toLowerCase(),
                            request.password()
                    )
            );
        } catch (AuthenticationException e) {
            throw new BadCredentialsException("Authentication failed");
        }

        User user = userRepository.findByEmail(request.email().toLowerCase())
                .orElseThrow(() -> new BadCredentialsException("Authentication failed"));

        String token = jwtUtil.generateToken(user.getId(), user.getEmail(), user.getRole().name());
        log.info("User authenticated: userId={}", user.getId());

        return new LoginResponse(token, user.getRole().name(), user.getId(), user.getDisplayName());
    }

    public UserProfileResponse getCurrentUserProfile(User currentUser) {
        return new UserProfileResponse(
                currentUser.getId(),
                currentUser.getEmail(),
                currentUser.getDisplayName(),
                currentUser.getRole().name(),
                currentUser.getCreatedAt()
        );
    }
}
