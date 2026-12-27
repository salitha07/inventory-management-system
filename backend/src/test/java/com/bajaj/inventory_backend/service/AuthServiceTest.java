package com.bajaj.inventory_backend.service;

import com.bajaj.inventory_backend.dto.auth.AuthResponse;
import com.bajaj.inventory_backend.dto.auth.LoginRequest;
import com.bajaj.inventory_backend.entity.Role;
import com.bajaj.inventory_backend.entity.RoleName;
import com.bajaj.inventory_backend.entity.User;
import com.bajaj.inventory_backend.repository.UserRepository;
import com.bajaj.inventory_backend.security.CustomUserDetailsService;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Base64;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuthServiceTest {

    private static final String JWT_SECRET = Base64.getEncoder()
            .encodeToString("0123456789abcdef0123456789abcdef".getBytes());
    private static final String PASSWORD = "Bajaj-Local-Dev-Admin-2026!";

    @Test
    void seededAdminCanLogInWithNormalizedEmailAndReceiveAdminJwt() {
        AuthFixture fixture = createFixture(
                "dev.admin@bajaj.example",
                RoleName.ADMIN
        );

        AuthResponse response = fixture.authService.login(
                new LoginRequest(" DEV.ADMIN@BAJAJ.EXAMPLE ", PASSWORD)
        );

        assertEquals("dev.admin@bajaj.example",
                fixture.jwtService.extractUsername(response.accessToken()));
        assertEquals("ADMIN", response.user().role());
        assertTrue(fixture.userDetailsService
                .loadUserByUsername(" DEV.ADMIN@BAJAJ.EXAMPLE ")
                .getAuthorities()
                .contains(new SimpleGrantedAuthority("ROLE_ADMIN")));
    }

    @Test
    void existingRegisteredUserCanStillLogInAndReceiveJwt() {
        AuthFixture fixture = createFixture(
                "cashier@example.test",
                RoleName.CASHIER
        );

        AuthResponse response = fixture.authService.login(
                new LoginRequest("cashier@example.test", PASSWORD)
        );

        assertEquals("cashier@example.test",
                fixture.jwtService.extractUsername(response.accessToken()));
        assertEquals("CASHIER", response.user().role());
        assertTrue(fixture.userDetailsService
                .loadUserByUsername("cashier@example.test")
                .getAuthorities()
                .contains(new SimpleGrantedAuthority("ROLE_CASHIER")));
    }

    private AuthFixture createFixture(String email, RoleName roleName) {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        Role role = new Role();
        role.setName(roleName);

        User user = new User();
        user.setEmail(email);
        user.setFullName("Test User");
        user.setPasswordHash(passwordEncoder.encode(PASSWORD));
        user.setRole(role);
        user.setActive(true);

        UserRepository userRepository = mock(UserRepository.class);
        when(userRepository.findByEmailIgnoreCase(email))
                .thenReturn(Optional.of(user));

        CustomUserDetailsService userDetailsService =
                new CustomUserDetailsService(userRepository);
        DaoAuthenticationProvider provider =
                new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        AuthenticationManager authenticationManager =
                new ProviderManager(provider);

        JwtService jwtService = new JwtService();
        ReflectionTestUtils.setField(jwtService, "secret", JWT_SECRET);
        ReflectionTestUtils.setField(jwtService, "jwtExpiration", 3_600_000L);

        AuthService authService = new AuthService(
                authenticationManager,
                userRepository,
                jwtService,
                mock(AuditService.class)
        );
        ReflectionTestUtils.setField(authService, "jwtExpiration", 3_600_000L);

        return new AuthFixture(authService, jwtService, userDetailsService);
    }

    private record AuthFixture(
            AuthService authService,
            JwtService jwtService,
            CustomUserDetailsService userDetailsService) {
    }
}
