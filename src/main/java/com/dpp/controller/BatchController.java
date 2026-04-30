package com.dpp.controller;

import com.dpp.entity.MerkleBatch;
import com.dpp.service.BlockchainService;
import com.dpp.service.ProductPassportService;
import com.dpp.service.VerificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * PHASE 2 - Batch Management Controller
 *
 * POST /api/batches/create      → Add hashed passports to a Merkle batch
 * POST /api/batches/{id}/close  → Close batch (compute final Merkle root)
 * POST /api/batches/{id}/anchor → Anchor Merkle root to blockchain
 */
@RestController
@RequestMapping("/api/batches")
@RequiredArgsConstructor
public class BatchController {

    private final ProductPassportService passportService;
    private final BlockchainService blockchainService;

    /**
     * Add a list of hashed passports to a batch and compute Merkle tree.
     *
     * Body: { "passportIds": ["uuid1", "uuid2", "uuid3"] }
     */
    @PostMapping("/create")
    @PreAuthorize("hasRole('MANUFACTURER') or hasRole('ADMIN')")
    public ResponseEntity<MerkleBatch> createBatch(@RequestBody BatchRequest req) throws Exception {
        MerkleBatch batch = passportService.createOrUpdateBatch(req.passportIds());
        return ResponseEntity.ok(batch);
    }

    /**
     * Close a batch — no more products can be added after this.
     * The Merkle root is final.
     */
    @PostMapping("/{id}/close")
    @PreAuthorize("hasRole('MANUFACTURER') or hasRole('ADMIN')")
    public ResponseEntity<MerkleBatch> closeBatch(@PathVariable String id) {
        return ResponseEntity.ok(passportService.closeBatch(id));
    }

    /**
     * Anchor the batch Merkle root to the blockchain.
     * In simulation mode, generates a fake tx hash.
     * In real mode (blockchain.enabled=true), sends to Polygon Mumbai.
     */
    @PostMapping("/{id}/anchor")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<MerkleBatch> anchorBatch(@PathVariable String id) {
        return ResponseEntity.ok(blockchainService.anchorBatch(id));
    }

    record BatchRequest(List<String> passportIds) {}
}
