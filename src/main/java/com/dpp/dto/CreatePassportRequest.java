package com.dpp.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * PHASE 1 - Request DTO for creating a new Digital Product Passport.
 * Sent by the manufacturer via POST /api/passports
 */
@Data
public class CreatePassportRequest {

    @NotBlank(message = "Product code is required")
    private String productCode;           // e.g. "BATT-2024-001"

    @NotBlank(message = "Product name is required")
    private String productName;           // e.g. "LiFePO4 Battery Pack 100Ah"

    @NotBlank(message = "Category is required")
    private String category;              // BATTERY | ELECTRONICS | TEXTILE

    private String manufacturerName;
    private String manufacturerCountry;
    private String manufacturerLicenseNo;

    @NotNull(message = "Manufacture date is required")
    private LocalDateTime manufacturedAt;

    private LocalDateTime expiresAt;

    // ---- CONSUMER-visible fields ----
    private String materials;             // JSON array
    private String hazardousSubstances;  // JSON array

    private Double carbonFootprintKgCo2;
    private String carbonMethodology;

    private Double recycledContentPercentage;
    private String recyclabilityScore;   // A/B/C/D

    private Integer repairabilityScore;  // 1-10
    private String repairManualUrl;
    private String spareParts;           // JSON array

    // ---- RECYCLER-only fields ----
    private String disassemblyInstructions;  // JSON step-by-step
    private String disassemblyTime;
    private String toolsRequired;

    // ---- REGULATOR-only fields ----
    private String supplyChainEvents;    // Full audit trail JSON
    private String certifications;       // CE, RoHS, etc. JSON
}
