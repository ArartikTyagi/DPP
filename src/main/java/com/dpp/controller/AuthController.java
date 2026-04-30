package com.dpp.controller;

import com.dpp.dto.JwtResponse;
import com.dpp.dto.LoginRequest;
import com.dpp.dto.RegisterRequest;
import com.dpp.entity.User;
import com.dpp.repository.UserRepository;
import com.dpp.security.JwtUtils;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * PHASE 3 - Authentication Controller
 *
 * POST /api/auth/register  → create new user account
 * POST /api/auth/login     → authenticate and receive JWT
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthenticationManager authManager;
    private final UserRepository userRepo;
    private final PasswordEncoder encoder;
    private final JwtUtils jwtUtils;

    /**
     * Register a new user.
     *
     * Example request body:
     * {
     *   "username": "recycler_co",
     *   "email": "ops@recycler.com",
     *   "password": "secure123",
     *   "organizationName": "GreenRecycle Ltd",
     *   "roles": ["ROLE_RECYCLER"]
     * }
     */
    @PostMapping("/register")
    public ResponseEntity<?> register(@Valid @RequestBody RegisterRequest req) {
        if (userRepo.existsByUsername(req.getUsername())) {
            return ResponseEntity.badRequest().body("Username already taken");
        }
        if (userRepo.existsByEmail(req.getEmail())) {
            return ResponseEntity.badRequest().body("Email already registered");
        }

        Set<User.UserRole> roles = (req.getRoles() == null || req.getRoles().isEmpty())
                ? Set.of(User.UserRole.ROLE_CONSUMER)
                : req.getRoles();

        User user = User.builder()
                .username(req.getUsername())
                .email(req.getEmail())
                .passwordHash(encoder.encode(req.getPassword()))
                .organizationName(req.getOrganizationName())
                .organizationCountry(req.getOrganizationCountry())
                .roles(roles)
                .build();

        userRepo.save(user);
        return ResponseEntity.ok("User registered successfully: " + req.getUsername());
    }

    /**
     * Login and receive a JWT token.
     *
     * Example request body:
     * { "username": "recycler_co", "password": "secure123" }
     *
     * Response:
     * { "token": "eyJhbGci...", "type": "Bearer", "roles": ["ROLE_RECYCLER"] }
     */
    @PostMapping("/login")
    public ResponseEntity<JwtResponse> login(@Valid @RequestBody LoginRequest req) {
        Authentication auth = authManager.authenticate(
                new UsernamePasswordAuthenticationToken(req.getUsername(), req.getPassword()));

        SecurityContextHolder.getContext().setAuthentication(auth);
        String jwt = jwtUtils.generateJwtToken(auth);

        org.springframework.security.core.userdetails.UserDetails userDetails =
                (org.springframework.security.core.userdetails.UserDetails) auth.getPrincipal();

        Set<String> roles = userDetails.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());

        User user = userRepo.findByUsername(req.getUsername()).orElseThrow();

        return ResponseEntity.ok(new JwtResponse(jwt, user.getId(), user.getUsername(), user.getEmail(), roles));
    }
}
