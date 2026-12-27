package com.bajaj.inventory_backend.service;

import com.bajaj.inventory_backend.dto.auth.AuthResponse;
import com.bajaj.inventory_backend.dto.auth.AuthenticatedUserResponse;
import com.bajaj.inventory_backend.dto.auth.LoginRequest;
import com.bajaj.inventory_backend.entity.User;
import com.bajaj.inventory_backend.repository.UserRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final JwtService jwtService;
    private final AuditService auditService;

    @Value("${app.jwt.expiration}")
    private long jwtExpiration;

    public AuthService(
            AuthenticationManager authenticationManager,
            UserRepository userRepository,
            JwtService jwtService,
            AuditService auditService) {
                
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.jwtService = jwtService;
        this.auditService = auditService;
        
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());

        // Verify email and password
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        email,
                        request.password()
                )
        );

        // Retrieve authenticated user
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found"));

        // Generate JWT
        String token = jwtService.generateToken(user.getEmail());

        // Prepare user information
        AuthenticatedUserResponse userResponse =
                new AuthenticatedUserResponse(
                        user.getId(),
                        user.getFullName(),
                        user.getEmail(),
                        user.getRole().getName().name(),
                        user.isActive()
                );

        // Save successful login audit log
        auditService.log(
                user,
                "LOGIN",
                "USER",
                user.getId(),
                "User logged in successfully"
        );

        // Return login response
        return new AuthResponse(
                token,
                "Bearer",
                jwtExpiration,
                userResponse
        );
    }

    @Transactional(readOnly = true)
    public AuthenticatedUserResponse getCurrentUser(String email) {

        User user = userRepository.findByEmailIgnoreCase(normalizeEmail(email))
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found"));

        return new AuthenticatedUserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole().getName().name(),
                user.isActive()
        );
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}