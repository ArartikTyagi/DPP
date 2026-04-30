package com.dpp.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;
import java.util.Set;

/**
 * PHASE 3 - User Entity with Role-Based Access
 * 
 * Roles control which passport fields each stakeholder can see:
 *   MANUFACTURER  -> Full access (create, update, view all)
 *   CONSUMER      -> Material list, carbon footprint, repairability score
 *   RECYCLER      -> Consumer fields + disassembly instructions + tools
 *   REGULATOR     -> Everything including full supply chain audit trail
 *   ADMIN         -> System management
 */
@Entity
@Table(name = "users")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(nullable = false, unique = true)
    private String username;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String passwordHash;

    private String organizationName;
    private String organizationCountry;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_roles", joinColumns = @JoinColumn(name = "user_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "role")
    private Set<UserRole> roles;

    @Builder.Default
    private boolean active = true;

    private LocalDateTime createdAt;
    private LocalDateTime lastLoginAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public enum UserRole {
        ROLE_ADMIN,
        ROLE_MANUFACTURER,
        ROLE_CONSUMER,
        ROLE_RECYCLER,
        ROLE_REGULATOR
    }
}
