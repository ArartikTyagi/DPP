package com.dpp.dto;

import com.dpp.entity.ProductPassport;
import lombok.Builder;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * PHASE 3 - Role-Based Response DTO
 * 
 * The same ProductPassport entity produces DIFFERENT responses
 * depending on the caller's role. This is the "Role-Based Data Slicing"
 * novelty described in the research paper.
 * 
 * CONSUMER   → Section 1 + 2 only
 * RECYCLER   → Section 1 + 2 + 3
 * REGULATOR  → All sections
 * MANUFACTURER → All sections
 */
@Data
@Builder
public class PassportResponse {

    // ---- SECTION 1: Always visible (Consumer+) ----
    private String id;
    private String productCode;
    private String productName;
    private String category;
    private String manufacturerName;
    private String manufacturerCountry;
    private LocalDateTime manufacturedAt;
    private LocalDateTime expiresAt;

    // Material composition
    private String materials;
    private String hazardousSubstances;

    // Carbon + sustainability
    private Double carbonFootprintKgCo2;
    private String carbonMethodology;
    private Double recycledContentPercentage;
    private String recyclabilityScore;

    // Repairability (consumer-visible summary)
    private Integer repairabilityScore;
    private String repairManualUrl;
    private String spareParts;

    // Cryptographic proof (consumer can verify authenticity)
    private String productHash;
    private String passportStatus;
    private String batchId;

    // ---- SECTION 2: Recycler+ ----
    private String disassemblyInstructions;  // null for consumers
    private String disassemblyTime;
    private String toolsRequired;

    // ---- SECTION 3: Regulator+ ----
    private String supplyChainEvents;        // null for consumers & recyclers
    private String certifications;
    private String digitalSignature;
    private String merkleProof;

    /**
     * Factory method: builds a response filtered to the given role.
     * 
     * @param pp   The full passport entity from database
     * @param role One of: ROLE_CONSUMER, ROLE_RECYCLER, ROLE_REGULATOR,
     *             ROLE_MANUFACTURER, ROLE_ADMIN, or PUBLIC (unauthenticated)
     */
    public static PassportResponse fromPassport(ProductPassport pp, String role) {
        PassportResponseBuilder builder = PassportResponse.builder()
                // Section 1 – always included
                .id(pp.getId())
                .productCode(pp.getProductCode())
                .productName(pp.getProductName())
                .category(pp.getCategory())
                .manufacturerName(pp.getManufacturerName())
                .manufacturerCountry(pp.getManufacturerCountry())
                .manufacturedAt(pp.getManufacturedAt())
                .expiresAt(pp.getExpiresAt())
                .materials(pp.getMaterials())
                .hazardousSubstances(pp.getHazardousSubstances())
                .carbonFootprintKgCo2(pp.getCarbonFootprintKgCo2())
                .carbonMethodology(pp.getCarbonMethodology())
                .recycledContentPercentage(pp.getRecycledContentPercentage())
                .recyclabilityScore(pp.getRecyclabilityScore())
                .repairabilityScore(pp.getRepairabilityScore())
                .repairManualUrl(pp.getRepairManualUrl())
                .spareParts(pp.getSpareParts())
                .productHash(pp.getProductHash())
                .passportStatus(pp.getStatus().name())
                .batchId(pp.getBatchId());

        // Section 2 – Recycler, Regulator, Manufacturer, Admin
        if (isRecyclerOrAbove(role)) {
            builder
                .disassemblyInstructions(pp.getDisassemblyInstructions())
                .disassemblyTime(pp.getDisassemblyTime())
                .toolsRequired(pp.getToolsRequired());
        }

        // Section 3 – Regulator, Manufacturer, Admin only
        if (isRegulatorOrAbove(role)) {
            builder
                .supplyChainEvents(pp.getSupplyChainEvents())
                .certifications(pp.getCertifications())
                .digitalSignature(pp.getDigitalSignature())
                .merkleProof(pp.getMerkleProof());
        }

        return builder.build();
    }

    private static boolean isRecyclerOrAbove(String role) {
        return role != null && (
            role.contains("RECYCLER") ||
            role.contains("REGULATOR") ||
            role.contains("MANUFACTURER") ||
            role.contains("ADMIN")
        );
    }

    private static boolean isRegulatorOrAbove(String role) {
        return role != null && (
            role.contains("REGULATOR") ||
            role.contains("MANUFACTURER") ||
            role.contains("ADMIN")
        );
    }
}
