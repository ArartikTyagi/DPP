package com.dpp.controller;

import com.dpp.dto.CreatePassportRequest;
import com.dpp.dto.PassportResponse;
import com.dpp.entity.ProductPassport;
import com.dpp.service.ProductPassportService;
import com.dpp.service.QRCodeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

/**
 * PHASE 1 + 2 + 3 - Product Passport REST Controller
 *
 * Endpoints:
 * POST /api/passports → Create new passport (MANUFACTURER)
 * GET /api/passports → List all passports (AUTH)
 * GET /api/passports/{code} → Get passport (role-filtered)
 * POST /api/passports/{id}/hash → Compute hash (MANUFACTURER)
 * GET /api/passports/{code}/qr → Download QR code PNG (PUBLIC)
 * GET /api/passports/search?q=... → Search passports (AUTH)
 */
@RestController
@RequestMapping("/api/passports")
@RequiredArgsConstructor
@Slf4j
public class PassportController {

    private final ProductPassportService passportService;
    private final QRCodeService qrCodeService;

    /**
     * CREATE a new Digital Product Passport.
     * Only MANUFACTURER or ADMIN can create passports.
     *
     * Example: POST /api/passports
     * Headers: Authorization: Bearer {jwt}
     * Body: { "productCode":"BATT-001", "productName":"Battery Pack", ... }
     */
    @PostMapping
    @PreAuthorize("hasRole('MANUFACTURER') or hasRole('ADMIN')")
    public ResponseEntity<ProductPassport> createPassport(
            @Valid @RequestBody CreatePassportRequest req) {
        ProductPassport created = passportService.createPassport(req);
        return ResponseEntity.ok(created);
    }

    /**
     * LIST all passports. Response is role-filtered.
     */
    @GetMapping
    public ResponseEntity<List<PassportResponse>> getAllPassports(Authentication auth) {
        String role = extractPrimaryRole(auth);
        List<PassportResponse> passports = passportService.findAll().stream()
                .map(pp -> PassportResponse.fromPassport(pp, role))
                .collect(Collectors.toList());
        return ResponseEntity.ok(passports);
    }

    /**
     * GET a single passport by product code. Role-filtered automatically.
     *
     * CONSUMER sees: materials, carbon footprint, repairability
     * RECYCLER sees: + disassembly instructions, tools
     * REGULATOR sees: + full audit trail, certifications, signatures
     *
     * Example: GET /api/passports/BATT-2024-001
     */
    @GetMapping("/{productCode}")
    public ResponseEntity<PassportResponse> getPassport(
            @PathVariable String productCode,
            Authentication auth) {
        String role = extractPrimaryRole(auth);
        PassportResponse response = passportService.getPassportByRole(productCode, role);
        return ResponseEntity.ok(response);
    }

    /**
     * HASH a passport (moves from DRAFT → HASHED status).
     * Must be called before adding to a Merkle batch.
     *
     * Example: POST /api/passports/{id}/hash
     */
    @PostMapping("/{id}/hash")
    @PreAuthorize("hasAuthority('ROLE_MANUFACTURER') or hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<?> hashPassport(@PathVariable String id) {
        try {
            ProductPassport passport = passportService.hashPassport(id);
            return ResponseEntity.ok(passport);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body("Error hashing passport: " + e.getMessage());
        }
    }

    /**
     * GENERATE and return a QR code PNG for a product.
     * PUBLIC endpoint — anyone with the product code can download the QR.
     *
     * Example: GET /api/passports/BATT-2024-001/qr
     * Response: image/png binary
     */
    @GetMapping(value = "/{productCode}/qr", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> getQRCode(@PathVariable String productCode) throws Exception {
        ProductPassport pp = passportService.findAll().stream()
                .filter(p -> p.getProductCode().equals(productCode))
                .findFirst()
                .orElseThrow(() -> new java.util.NoSuchElementException("Product not found: " + productCode));

        if (pp.getProductHash() == null) {
            return ResponseEntity.badRequest().build(); // Must be hashed first
        }

        byte[] qrBytes = qrCodeService.generateQRCode(
                pp.getProductCode(),
                pp.getProductHash(),
                pp.getDigitalSignature(),
                pp.getBatchId(),
                null // merkleRoot fetched inside service
        );

        HttpHeaders headers = new HttpHeaders();
        headers.set("Content-Disposition",
                "attachment; filename=\"" + productCode + "_passport_qr.png\"");
        return ResponseEntity.ok().headers(headers).body(qrBytes);
    }

    /**
     * SEARCH passports by name or manufacturer.
     * Example: GET /api/passports/search?q=battery
     */
    @GetMapping("/search")
    public ResponseEntity<?> search(@RequestParam String q, Authentication auth) {
        String role = extractPrimaryRole(auth);
        // Simple search via JPA (upgrade to Elasticsearch for Phase 4)
        List<PassportResponse> results = passportService.findAll().stream()
                .filter(pp -> pp.getProductName().toLowerCase().contains(q.toLowerCase())
                        || (pp.getManufacturerName() != null
                                && pp.getManufacturerName().toLowerCase().contains(q.toLowerCase())))
                .map(pp -> PassportResponse.fromPassport(pp, role))
                .collect(Collectors.toList());
        return ResponseEntity.ok(results);
    }

    // ---- helpers ----

    private String extractPrimaryRole(Authentication auth) {
        if (auth == null || !auth.isAuthenticated())
            return "PUBLIC";
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .findFirst()
                .orElse("PUBLIC");
    }
}
