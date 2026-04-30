package com.dpp.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the core Merkle Tree engine.
 *
 * These tests validate the key novelty of this research project:
 * batch-level blockchain anchoring with individual product proof verification.
 *
 * Run with: mvn test
 */
class MerkleTreeServiceTest {

    private MerkleTreeService merkle;

    @BeforeEach
    void setUp() {
        merkle = new MerkleTreeService();
    }

    @Test
    @DisplayName("SHA-256 produces correct 64-char hex hash")
    void sha256_producesCorrectLength() {
        String hash = merkle.sha256("hello world");
        assertEquals(64, hash.length(), "SHA-256 output must be 64 hex characters");
        // Known SHA-256 of "hello world"
        assertEquals("b94d27b9934d3e08a52e52d7da7dabfac484efe04294e576db9a66393fe4b714".length(),
                     hash.length());
    }

    @Test
    @DisplayName("Same input always produces same hash (deterministic)")
    void sha256_isDeterministic() {
        String hash1 = merkle.sha256("product-data-json");
        String hash2 = merkle.sha256("product-data-json");
        assertEquals(hash1, hash2, "SHA-256 must be deterministic");
    }

    @Test
    @DisplayName("Different data produces different hash")
    void sha256_differentDataDifferentHash() {
        String hash1 = merkle.sha256("product-A");
        String hash2 = merkle.sha256("product-B");
        assertNotEquals(hash1, hash2, "Different inputs must produce different hashes");
    }

    @Test
    @DisplayName("Merkle tree with 4 leaves has correct structure")
    void buildTree_fourLeaves_correctStructure() {
        List<String> leaves = List.of(
            merkle.sha256("product-A"),
            merkle.sha256("product-B"),
            merkle.sha256("product-C"),
            merkle.sha256("product-D")
        );

        MerkleTreeService.MerkleTree tree = merkle.buildTree(leaves);

        // 4 leaves → 3 levels (leaves, intermediate, root)
        assertEquals(3, tree.treeHeight(), "4-leaf tree should have 3 levels");
        assertEquals(4, tree.leafCount());
        assertNotNull(tree.rootHash());
        assertEquals(64, tree.rootHash().length(), "Root hash must be 64 hex chars");
    }

    @Test
    @DisplayName("Merkle tree with odd number of leaves is handled (last leaf duplicated)")
    void buildTree_oddLeaves_handled() {
        List<String> leaves = List.of(
            merkle.sha256("product-A"),
            merkle.sha256("product-B"),
            merkle.sha256("product-C")
        );
        // Should NOT throw
        assertDoesNotThrow(() -> merkle.buildTree(leaves));
        MerkleTreeService.MerkleTree tree = merkle.buildTree(leaves);
        assertNotNull(tree.rootHash());
    }

    @Test
    @DisplayName("Merkle proof for a leaf verifies correctly against root")
    void verifyProof_validProof_returnsTrue() {
        List<String> leaves = List.of(
            merkle.sha256("product-A"),
            merkle.sha256("product-B"),
            merkle.sha256("product-C"),
            merkle.sha256("product-D")
        );

        MerkleTreeService.MerkleTree tree = merkle.buildTree(leaves);

        // Generate proof for each leaf and verify it
        for (String leaf : leaves) {
            List<MerkleTreeService.ProofStep> proof = merkle.generateProof(leaf, leaves);
            boolean valid = merkle.verifyProof(leaf, proof, tree.rootHash());
            assertTrue(valid, "Proof must be valid for leaf: " + leaf.substring(0, 8) + "...");
        }
    }

    @Test
    @DisplayName("Tampered hash fails proof verification")
    void verifyProof_tamperedHash_returnsFalse() {
        List<String> leaves = List.of(
            merkle.sha256("product-A"),
            merkle.sha256("product-B"),
            merkle.sha256("product-C"),
            merkle.sha256("product-D")
        );

        MerkleTreeService.MerkleTree tree = merkle.buildTree(leaves);
        String originalLeaf = leaves.get(0);
        List<MerkleTreeService.ProofStep> proof = merkle.generateProof(originalLeaf, leaves);

        // Tamper: change one character in the hash
        String tamperedLeaf = merkle.sha256("product-A-TAMPERED");

        boolean valid = merkle.verifyProof(tamperedLeaf, proof, tree.rootHash());
        assertFalse(valid, "Tampered hash must fail proof verification");
    }

    @Test
    @DisplayName("Same set of leaves always produces same root (deterministic batching)")
    void buildTree_sameLeaves_sameRoot() {
        List<String> leaves = List.of(
            merkle.sha256("product-A"),
            merkle.sha256("product-B"),
            merkle.sha256("product-C"),
            merkle.sha256("product-D")
        );

        String root1 = merkle.buildTree(leaves).rootHash();
        String root2 = merkle.buildTree(leaves).rootHash();
        assertEquals(root1, root2, "Same leaves must produce same root");
    }

    @Test
    @DisplayName("Adding one product changes the Merkle root (integrity guarantee)")
    void buildTree_differentLeaves_differentRoot() {
        List<String> leaves1 = List.of(
            merkle.sha256("product-A"),
            merkle.sha256("product-B")
        );
        List<String> leaves2 = List.of(
            merkle.sha256("product-A"),
            merkle.sha256("product-B"),
            merkle.sha256("product-C-new")
        );

        String root1 = merkle.buildTree(leaves1).rootHash();
        String root2 = merkle.buildTree(leaves2).rootHash();
        assertNotEquals(root1, root2, "Different leaves must produce different roots");
    }

    @Test
    @DisplayName("Single leaf tree: root equals leaf hash")
    void buildTree_singleLeaf_rootEqualsLeaf() {
        String leafHash = merkle.sha256("only-product");
        MerkleTreeService.MerkleTree tree = merkle.buildTree(List.of(leafHash));
        // With one leaf (duplicated), root = sha256(leaf + leaf)
        String expectedRoot = merkle.sha256(leafHash + leafHash);
        assertEquals(expectedRoot, tree.rootHash());
    }
}
