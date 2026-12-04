package com.sirius.sirius.config;

import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.enums.Role;
import com.sirius.sirius.store.repository.UserRepository;
import com.sirius.sirius.util.PostgresAdvisoryLock;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.Locale;

@Component
@RequiredArgsConstructor
public class BootstrapAdminInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(BootstrapAdminInitializer.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final PostgresAdvisoryLock advisoryLock;

    @Value("${app.bootstrap-admin.email:}")
    private String email;

    @Value("${app.bootstrap-admin.password:}")
    private String password;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        boolean hasEmail = email != null && !email.isBlank();
        boolean hasPassword = password != null && !password.isBlank();
        String normalizedEmail = hasEmail ? email.trim().toLowerCase(Locale.ROOT) : null;

        if (!hasEmail && !hasPassword) {
            if (!userRepository.existsByRole(Role.ADMIN)) {
                log.warn("No administrator exists. Set APP_BOOTSTRAP_ADMIN_EMAIL and APP_BOOTSTRAP_ADMIN_PASSWORD to create one.");
            }
            return;
        }
        if (!hasEmail || !hasPassword) {
            throw new IllegalStateException("Bootstrap administrator requires both email and password");
        }
        if (password.length() < 12) {
            throw new IllegalStateException("Bootstrap administrator requires a password of at least 12 characters");
        }

        advisoryLock.lock("bootstrap-initial-admin");

        if (userRepository.existsByRole(Role.ADMIN)) {
            userRepository.findByEmailIgnoreCase(normalizedEmail).ifPresentOrElse(existing -> {
                if (existing.getRole() != Role.ADMIN) {
                    throw new IllegalStateException("Bootstrap administrator email is already used by a non-admin account");
                }
                log.info("Bootstrap administrator already exists; skipping creation");
            }, () -> log.warn("An administrator already exists; bootstrap administrator was not created"));
            return;
        }

        userRepository.findByEmailIgnoreCase(normalizedEmail).ifPresent(existing -> {
            throw new IllegalStateException("Bootstrap administrator email is already used by an existing account");
        });

        UserEntity admin = new UserEntity();
        admin.setFullName(normalizedEmail);
        admin.setEmail(normalizedEmail);
        admin.setPassword(passwordEncoder.encode(password));
        admin.setRole(Role.ADMIN);
        userRepository.save(admin);
        log.info("Bootstrap administrator created");
    }
}
