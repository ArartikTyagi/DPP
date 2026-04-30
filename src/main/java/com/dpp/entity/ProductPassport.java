package com.dpp.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;
import java.util.List;

/**
 * PHASE 1 - Core Entity
 * 
 * Represents a Digital Product Passport stored off-chain in PostgreSQL.
 * The hash of this object is what gets anchored to the blockchain (in batches).
 * 
 * Fields are designed for EU Regulation 2023/1542 compliance:
 * - Material composition
 * - Carbon footprint
 * - Repairability information
 * - Recycled content
 */
@Entity
@Table(name = "product_passports")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductPassport {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    // ---- PRODUCT IDENTITY ----
    @Column(nullable = false, unique = true)
    private String productCode;         // e.g., "BATT-2024-001"

    @Column(nullable = false)
    private String productName;         // e.g., "LiFePO4 Battery Pack 100Ah"

    @Column(nullable = false)
    private String category;            // BATTERY, ELECTRONICS, TEXTILE, etc.

    private String manufacturerName;
    private String manufacturerCountry;
    private String manufacturerLicenseNo;

    // ---- DATES ----
    @Column(nullable = false)
    private LocalDateTime manufacturedAt;

    private LocalDateTime expiresAt;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    // ---- MATERIAL COMPOSITION (Consumer visible) ----
    @Column(columnDefinition = "TEXT")
    private String materials;           // JSON: [{"name":"Lithium","percentage":8.5,"origin":"Chile"}]

    @Column(columnDefinition = "TEXT")
    private String hazardousSubstances; // JSON: [{"substance":"Cobalt","threshold":"0.01%"}]

    // ---- CARBON FOOTPRINT (Consumer + Regulator) ----
    private Double carbonFootprintKgCo2;
    private String carbonMethodology;   // e.g., "ISO 14067:2018"

    // ---- RECYCLED CONTENT (Consumer + Regulator) ----
    private Double recycledContentPercentage;
    private String recyclabilityScore; // A, B, C, D

    // ---- REPAIRABILITY (Consumer + Recycler) ----
    private Integer repairabilityScore; // 1-10
    private String repairManualUrl;
    private String spareParts;          // JSON: [{"partId":"BP-001","available":true}]

    // ---- DISASSEMBLY (Recycler only) ----
    @Column(columnDefinition = "TEXT")
    private String disassemblyInstructions; // Step-by-step JSON

    private String disassemblyTime;     // e.g., "45 minutes"
    private String toolsRequired;       // JSON array

    // ---- SUPPLY CHAIN (Regulator only) ----
    @Column(columnDefinition = "TEXT")
    private String supplyChainEvents;   // JSON: full audit trail

    private String certifications;      // JSON: [{"type":"CE","issuedBy":"TÜV","validUntil":"2027"}]

    // ---- CRYPTOGRAPHIC FIELDS ----
    @Column(unique = true, columnDefinition = "TEXT")
    private String productHash;         // SHA-256 of all product fields

    @Column(columnDefinition = "TEXT")
    private String digitalSignature;    // RSA/ECDSA signature of productHash

    @Column(columnDefinition = "TEXT")
    private String merkleProof;         // JSON: proof path for batch verification

    private String batchId;             // Links to MerkleBatch

    // ---- STATUS ----
    @Enumerated(EnumType.STRING)
    @Builder.Default
    private PassportStatus status = PassportStatus.DRAFT;

    // ---- LIFECYCLE ----
    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public enum PassportStatus {
        DRAFT,          // Created but not yet hashed
        HASHED,         // Hash computed, awaiting batch
        IN_BATCH,       // Part of a Merkle batch
        ANCHORED,       // Batch root anchored to blockchain
        REVOKED         // Withdrawn/recalled
    }
}
