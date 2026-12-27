package com.bajaj.inventory_backend.config;

import com.bajaj.inventory_backend.entity.Role;
import com.bajaj.inventory_backend.entity.RoleName;
import com.bajaj.inventory_backend.entity.User;
import com.bajaj.inventory_backend.repository.RoleRepository;
import com.bajaj.inventory_backend.repository.UserRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Locale;

@Component
@Profile("dev")
public class DevelopmentAdminBootstrapRunner implements CommandLineRunner {

    private static final Logger logger =
            LoggerFactory.getLogger(DevelopmentAdminBootstrapRunner.class);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String fullName;
    private final String password;

    public DevelopmentAdminBootstrapRunner(
            UserRepository userRepository,
            RoleRepository roleRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.dev-admin.email}") String email,
            @Value("${app.dev-admin.full-name}") String fullName,
            @Value("${app.dev-admin.password}") String password) {

        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.email = email.trim().toLowerCase(Locale.ROOT);
        this.fullName = fullName.trim();
        this.password = password;
    }

    @Override
    public void run(String... args) {
        if (email.isBlank() || fullName.isBlank() || password.isBlank()) {
            throw new IllegalStateException(
                    "Development admin email, name, and password must be configured."
            );
        }

        Role adminRole = roleRepository.findByName(RoleName.ADMIN)
                .orElseThrow(() -> new IllegalStateException(
                        "ADMIN role not found. Verify Flyway migrations completed."
                ));

        var existingUser = userRepository.findByEmailIgnoreCase(email);
        if (existingUser.isPresent()) {
            User user = existingUser.get();
            if (user.getRole().getName() != RoleName.ADMIN) {
                throw new IllegalStateException(
                        "Development admin email is already assigned to a non-ADMIN user; "
                                + "the existing account was not changed."
                );
            }
            if (!passwordEncoder.matches(password, user.getPasswordHash())) {
                throw new IllegalStateException(
                        "Development ADMIN account already exists with a different password; "
                                + "the existing password was not changed."
                );
            }
            logger.info("Development ADMIN account already exists; leaving it unchanged.");
            return;
        }

        User admin = new User();
        admin.setFullName(fullName);
        admin.setEmail(email);
        admin.setPasswordHash(passwordEncoder.encode(password));
        admin.setRole(adminRole);
        admin.setActive(true);

        userRepository.save(admin);
        logger.info("Development ADMIN account created.");
    }
}
