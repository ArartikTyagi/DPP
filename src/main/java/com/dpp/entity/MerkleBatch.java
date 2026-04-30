package com.dpp.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;

/**
 * PHASE 1 & 2 - Merkle Batch Entity
 * 
 * A batch collects many product passports. The Merkle root of all
 * passport hashes in this batch is the ONLY thing sent to the blockchain.
 * 
 * This reduces blockchain transactions from N (per product) to 1 (per batch).
 * Cost reduction: ~99% compared to per-item anchoring.
 */
@Entity
@Table(name = "merkle_batches")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MerkleBatch {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(nullable = false, unique = true)
    private String batchCode;           // e.g., "BATCH-2024-001"

    // The root hash of the Merkle tree built from all product hashes in this batch
    @Column(unique = true)
    private String merkleRoot;

    // JSON: full Merkle tree structure (leaf hashes + intermediate nodes)
    @Column(columnDefinition = "TEXT")
    private String merkleTreeJson;

    // Number of products in this batch
    private Integer productCount;

    // Blockchain anchoring details (Phase 2)
    private String blockchainTxHash;       // Transaction hash on Polygon
    private String blockchainNetwork;      // e.g., "polygon-mumbai"
    private Long blockNumber;              // Block where tx was confirmed
    private String contractAddress;        // Smart contract that stored the root

    @Enumerated(EnumType.STRING)
    @Builder.Default
    private BatchStatus status = BatchStatus.OPEN;

    private LocalDateTime createdAt;
    private LocalDateTime closedAt;
    private LocalDateTime anchoredAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public enum BatchStatus {
        OPEN,       // Accepting new products
        CLOSED,     // No more products; Merkle tree computed
        ANCHORING,  // Blockchain transaction submitted
        ANCHORED,   // Confirmed on blockchain
        FAILED      // Blockchain tx failed (will retry)
    }
}
