package com.bajaj.inventory_backend.config;

import com.bajaj.inventory_backend.entity.Role;
import com.bajaj.inventory_backend.entity.RoleName;
import com.bajaj.inventory_backend.entity.User;
import com.bajaj.inventory_backend.repository.RoleRepository;
import com.bajaj.inventory_backend.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DevelopmentAdminBootstrapRunnerTest {

    private static final String EMAIL = "dev.admin@bajaj.example";
    private static final String PASSWORD = "Bajaj-Local-Dev-Admin-2026!";

    private final UserRepository userRepository = mock(UserRepository.class);
    private final RoleRepository roleRepository = mock(RoleRepository.class);
    private final PasswordEncoder passwordEncoder =
            spy(new BCryptPasswordEncoder());

    private Role adminRole;
    private DevelopmentAdminBootstrapRunner runner;

    @BeforeEach
    void setUp() {
        adminRole = new Role();
        adminRole.setName(RoleName.ADMIN);
        when(roleRepository.findByName(RoleName.ADMIN))
                .thenReturn(Optional.of(adminRole));

        runner = new DevelopmentAdminBootstrapRunner(
                userRepository,
                roleRepository,
                passwordEncoder,
                " DEV.ADMIN@BAJAJ.EXAMPLE ",
                "Development Administrator",
                PASSWORD
        );
    }

    @Test
    void createsBcryptAdminOnceAndLeavesItUnchangedOnRestart() {
        when(userRepository.findByEmailIgnoreCase(EMAIL))
                .thenReturn(Optional.empty());

        runner.run();

        var savedUser = org.mockito.ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(savedUser.capture());
        User user = savedUser.getValue();
        when(userRepository.findByEmailIgnoreCase(EMAIL))
                .thenReturn(Optional.of(user));
        runner.run();

        verify(userRepository, times(1)).save(any(User.class));
        assertEquals(EMAIL, user.getEmail());
        assertEquals("Development Administrator", user.getFullName());
        assertSame(adminRole, user.getRole());
        assertTrue(user.isActive());
        assertNotEquals(PASSWORD, user.getPasswordHash());
        assertTrue(passwordEncoder.matches(PASSWORD, user.getPasswordHash()));
    }

    @Test
    void doesNotChangeExistingAdminPassword() {
        User existing = adminUser();
        existing.setPasswordHash(new BCryptPasswordEncoder().encode(PASSWORD));
        when(userRepository.findByEmailIgnoreCase(EMAIL))
                .thenReturn(Optional.of(existing));

        runner.run();

        verify(userRepository, never()).save(any(User.class));
        assertTrue(passwordEncoder.matches(PASSWORD, existing.getPasswordHash()));
    }

    @Test
    void doesNotReplaceAnExistingAdminPasswordThatDiffers() {
        when(userRepository.findByEmailIgnoreCase(EMAIL))
                .thenReturn(Optional.of(adminUser()));

        assertThrows(IllegalStateException.class, () -> runner.run());

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void refusesToReplaceExistingNonAdminAccount() {
        User existingUser = adminUser();
        Role cashierRole = new Role();
        cashierRole.setName(RoleName.CASHIER);
        existingUser.setRole(cashierRole);
        when(userRepository.findByEmailIgnoreCase(EMAIL))
                .thenReturn(Optional.of(existingUser));

        assertThrows(IllegalStateException.class, () -> runner.run());

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void checksForAdminRoleBeforeLookingUpOrCreatingUser() {
        when(roleRepository.findByName(RoleName.ADMIN))
                .thenReturn(Optional.empty());

        assertThrows(IllegalStateException.class, () -> runner.run());

        verifyNoInteractions(userRepository);
    }

    private User adminUser() {
        User user = new User();
        user.setEmail(EMAIL);
        user.setFullName("Development Administrator");
        user.setPasswordHash("existing-hash");
        user.setRole(adminRole);
        user.setActive(true);
        return user;
    }
}
