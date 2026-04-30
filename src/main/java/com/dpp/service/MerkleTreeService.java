package com.dpp.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

/**
 * PHASE 1 - Core Novelty: Merkle Tree Engine
 * 
 * This is the key patentable component of the system.
 * 
 * HOW IT WORKS:
 *   1. Each product passport is hashed individually (SHA-256)
 *   2. Hashes are arranged as leaves of a Merkle tree
 *   3. Pairs of hashes are combined and hashed again up the tree
 *   4. Only the ROOT HASH is sent to the blockchain
 * 
 * WHY THIS IS NOVEL:
 *   - Traditional: 1 blockchain tx per product (expensive, ~$5/item)
 *   - Our approach: 1 blockchain tx per BATCH of N products (~$0.05/item)
 *   - Each product can still prove it's in the batch via its "Merkle Proof"
 * 
 * MERKLE PROOF:
 *   A proof is a list of sibling hashes that lets you verify
 *   a single product's hash is part of the batch WITHOUT downloading
 *   all other hashes. This enables offline verification!
 * 
 *                     [Root Hash]            <- Anchored to blockchain
 *                    /           \
 *              [H(AB)]          [H(CD)]     <- Intermediate nodes
 *             /       \        /       \
 *          [H(A)]  [H(B)]  [H(C)]  [H(D)] <- Product hashes (leaves)
 * 
 * To verify product A: provide H(B) and H(CD).
 * Recompute: H(H(H(A) + H(B)) + H(CD)) == Root? ✓
 */
@Service
@Slf4j
public class MerkleTreeService {

    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * Compute SHA-256 hash of any string (hex encoded)
     */
    public String sha256(String data) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(data.getBytes(StandardCharsets.UTF_8));
            return bytesToHex(hashBytes);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }

    /**
     * Compute SHA-256 hash of all passport fields combined.
     * This creates a unique fingerprint for the product data.
     * 
     * @param canonicalJson A deterministic (sorted keys) JSON of all passport fields
     */
    public String hashPassport(String canonicalJson) {
        return sha256(canonicalJson);
    }

    /**
     * Build a Merkle Tree from a list of leaf hashes.
     * Returns the complete tree as a list of levels (bottom = leaves, top = root).
     * 
     * @param leafHashes SHA-256 hashes of individual product passports
     * @return MerkleTree containing the root hash and full tree structure
     */
    public MerkleTree buildTree(List<String> leafHashes) {
        if (leafHashes == null || leafHashes.isEmpty()) {
            throw new IllegalArgumentException("Cannot build Merkle tree: no leaf hashes provided");
        }

        // Make mutable copy, ensure even number of leaves (duplicate last if odd)
        List<String> currentLevel = new ArrayList<>(leafHashes);
        if (currentLevel.size() % 2 != 0) {
            currentLevel.add(currentLevel.get(currentLevel.size() - 1)); // Duplicate last leaf
            log.debug("Odd number of leaves — duplicated last leaf for balanced tree");
        }

        List<List<String>> tree = new ArrayList<>();
        tree.add(new ArrayList<>(currentLevel)); // Level 0 = leaves

        // Build tree bottom-up by hashing pairs
        while (currentLevel.size() > 1) {
            List<String> nextLevel = new ArrayList<>();
            for (int i = 0; i < currentLevel.size(); i += 2) {
                String left = currentLevel.get(i);
                String right = (i + 1 < currentLevel.size()) 
                               ? currentLevel.get(i + 1) 
                               : left; // Duplicate if odd
                String combined = sha256(left + right);
                nextLevel.add(combined);
            }
            tree.add(nextLevel);
            currentLevel = nextLevel;
        }

        String rootHash = currentLevel.get(0);
        log.info("Merkle tree built: {} leaves → root hash: {}", leafHashes.size(), rootHash.substring(0, 16) + "...");

        return new MerkleTree(rootHash, tree, leafHashes);
    }

    /**
     * Generate a Merkle Proof for a specific leaf (product) in the tree.
     * 
     * The proof allows ANYONE to verify that a product is in the batch
     * WITHOUT knowing all other products (privacy-preserving!).
     * 
     * @param leafHash    The hash of the product to prove
     * @param allLeafHashes All leaf hashes in the same batch
     * @return A list of (hash, position) pairs forming the proof path
     */
    public List<ProofStep> generateProof(String leafHash, List<String> allLeafHashes) {
        List<String> currentLevel = new ArrayList<>(allLeafHashes);
        if (currentLevel.size() % 2 != 0) {
            currentLevel.add(currentLevel.get(currentLevel.size() - 1));
        }

        List<ProofStep> proof = new ArrayList<>();
        String target = leafHash;

        while (currentLevel.size() > 1) {
            int index = currentLevel.indexOf(target);
            if (index == -1) {
                throw new IllegalArgumentException("Leaf hash not found in tree");
            }

            // Get sibling
            int siblingIndex = (index % 2 == 0) ? index + 1 : index - 1;
            if (siblingIndex < currentLevel.size()) {
                String sibling = currentLevel.get(siblingIndex);
                String position = (index % 2 == 0) ? "RIGHT" : "LEFT";
                proof.add(new ProofStep(sibling, position));
            }

            // Move up the tree
            List<String> nextLevel = new ArrayList<>();
            for (int i = 0; i < currentLevel.size(); i += 2) {
                String left = currentLevel.get(i);
                String right = (i + 1 < currentLevel.size()) ? currentLevel.get(i + 1) : left;
                nextLevel.add(sha256(left + right));
            }

            // Target for next iteration
            target = sha256(
                (index % 2 == 0) 
                ? target + currentLevel.get(Math.min(index + 1, currentLevel.size() - 1))
                : currentLevel.get(index - 1) + target
            );
            currentLevel = nextLevel;
        }

        return proof;
    }

    /**
     * Verify a Merkle Proof without contacting the blockchain.
     * This is the OFFLINE VERIFICATION mechanism.
     * 
     * @param leafHash   The product's hash to verify
     * @param proof      The Merkle proof steps
     * @param merkleRoot The expected root hash (from blockchain or QR code)
     */
    public boolean verifyProof(String leafHash, List<ProofStep> proof, String merkleRoot) {
        String computedHash = leafHash;

        for (ProofStep step : proof) {
            if ("RIGHT".equals(step.position())) {
                computedHash = sha256(computedHash + step.siblingHash());
            } else {
                computedHash = sha256(step.siblingHash() + computedHash);
            }
        }

        boolean valid = computedHash.equals(merkleRoot);
        log.debug("Proof verification: {} (computed: {})", valid ? "VALID" : "INVALID", 
                  computedHash.substring(0, 16) + "...");
        return valid;
    }

    // ---- Helper methods ----

    private String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    // ---- Inner Data Classes ----

    public record MerkleTree(
            String rootHash,
            List<List<String>> levels,
            List<String> leafHashes
    ) {
        public int leafCount() { return leafHashes.size(); }
        public int treeHeight() { return levels.size(); }
    }

    public record ProofStep(
            String siblingHash,
            String position    // "LEFT" or "RIGHT" - indicates where sibling sits
    ) {}
}
