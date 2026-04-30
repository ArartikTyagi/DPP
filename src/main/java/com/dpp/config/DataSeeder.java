package com.dpp.config;

import com.dpp.entity.User;
import com.dpp.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * Seeds initial demo users on first startup.
 * Demonstrates all four roles for testing role-based access.
 *
 * DEMO CREDENTIALS (change in production!):
 *   admin        / admin123    → ADMIN
 *   manufacturer / mfg123      → MANUFACTURER
 *   recycler     / rec123      → RECYCLER
 *   regulator    / reg123      → REGULATOR
 *   consumer     / con123      → CONSUMER
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DataSeeder implements CommandLineRunner {

    private final UserRepository userRepo;
    private final PasswordEncoder encoder;

    @Override
    public void run(String... args) {
        if (userRepo.count() > 0) {
            log.info("Database already seeded — skipping");
            return;
        }

        createUser("admin",        "admin@dpp.local",        "admin123",  Set.of(User.UserRole.ROLE_ADMIN));
        createUser("manufacturer", "mfg@acmecorp.com",       "mfg123",    Set.of(User.UserRole.ROLE_MANUFACTURER));
        createUser("recycler",     "ops@greenrecycle.com",   "rec123",    Set.of(User.UserRole.ROLE_RECYCLER));
        createUser("regulator",    "audit@euregulator.eu",   "reg123",    Set.of(User.UserRole.ROLE_REGULATOR));
        createUser("consumer",     "alice@example.com",      "con123",    Set.of(User.UserRole.ROLE_CONSUMER));

        log.info("""
                ╔═══════════════════════════════════════════════╗
                ║  DEMO USERS CREATED                           ║
                ║  admin        / admin123   → ADMIN            ║
                ║  manufacturer / mfg123     → MANUFACTURER     ║
                ║  recycler     / rec123     → RECYCLER         ║
                ║  regulator    / reg123     → REGULATOR        ║
                ║  consumer     / con123     → CONSUMER         ║
                ╚═══════════════════════════════════════════════╝
                """);
    }

    private void createUser(String username, String email, String password, Set<User.UserRole> roles) {
        User user = User.builder()
                .username(username)
                .email(email)
                .passwordHash(encoder.encode(password))
                .organizationName(username + " Org")
                .roles(roles)
                .active(true)
                .build();
        userRepo.save(user);
        log.debug("Seeded user: {}", username);
    }
}
