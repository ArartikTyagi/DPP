package com.dpp.controller;

import com.dpp.service.VerificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * PHASE 2 - Public Verification Controller
 *
 * PUBLIC endpoint — no authentication needed.
 * This is what gets hit when a consumer scans a QR code.
 *
 * GET /api/verify/{productCode}
 *
 * Response example:
 * {
 *   "productCode": "BATT-2024-001",
 *   "productName": "LiFePO4 Battery Pack",
 *   "overallValid": true,
 *   "signatureValid": true,
 *   "merkleProofValid": true,
 *   "blockchainAnchored": true,
 *   "summary": "FULLY_VERIFIED",
 *   "batchId": "BATCH-001",
 *   "merkleRoot": "a1b2c3...",
 *   "blockchainTxHash": "0xdeadbeef...",
 *   "blockchainNetwork": "polygon-mumbai"
 * }
 */
@RestController
@RequestMapping("/api/verify")
@RequiredArgsConstructor
public class VerificationController {

    private final VerificationService verificationService;

    /**
     * Verify a product passport by its product code.
     * Returns a 3-layer verification result (signature + Merkle + blockchain).
     *
     * This URL is embedded in every QR code.
     * No JWT needed — anyone can verify.
     */
    @GetMapping("/{productCode}")
    public ResponseEntity<VerificationService.VerificationResult> verify(
            @PathVariable String productCode) {
        VerificationService.VerificationResult result = verificationService.verify(productCode);
        // Return 200 regardless — the "valid" field indicates authenticity
        return ResponseEntity.ok(result);
    }

    /**
     * Batch verify multiple product codes at once.
     * Useful for customs officers checking a shipment.
     *
     * POST /api/verify/batch
     * Body: { "productCodes": ["BATT-001", "BATT-002", "BATT-003"] }
     */
    @PostMapping("/batch")
    public ResponseEntity<?> verifyBatch(@RequestBody BatchVerifyRequest req) {
        var results = req.productCodes().stream()
                .map(verificationService::verify)
                .toList();
        return ResponseEntity.ok(results);
    }

    record BatchVerifyRequest(java.util.List<String> productCodes) {}
}
