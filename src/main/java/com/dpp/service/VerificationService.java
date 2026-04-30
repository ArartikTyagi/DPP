package com.dpp.service;

import com.dpp.entity.MerkleBatch;
import com.dpp.entity.ProductPassport;
import com.dpp.repository.MerkleBatchRepository;
import com.dpp.repository.ProductPassportRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.NoSuchElementException;

/**
 * PHASE 2 - Verification Service (Offline + Online)
 * 
 * Verifies a product passport's authenticity through multiple layers:
 * 
 *   LAYER 1 - Signature check: RSA.verify(hash, signature, pubKey)
 *             → Proves data was signed by the manufacturer
 *             → Works OFFLINE (no internet needed)
 * 
 *   LAYER 2 - Merkle proof check: recompute path → compare to batch root
 *             → Proves this product is part of the announced batch
 *             → Works OFFLINE with the proof stored in QR code
 * 
 *   LAYER 3 - Blockchain check: is batch root anchored on Polygon?
 *             → Proves the batch was committed to an immutable ledger
 *             → Requires internet (or just the tx hash for lookup)
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class VerificationService {

    private final ProductPassportRepository passportRepo;
    private final MerkleBatchRepository batchRepo;
    private final CryptoService cryptoService;
    private final MerkleTreeService merkleService;
    private final BlockchainService blockchainService;
    private final ObjectMapper objectMapper;

    /**
     * Full 3-layer verification of a product passport.
     * This is what the /api/verify/{productCode} endpoint calls.
     */
    public VerificationResult verify(String productCode) {
        VerificationResult result = new VerificationResult(productCode);

        try {
            ProductPassport pp = passportRepo.findByProductCode(productCode)
                    .orElseThrow(() -> new NoSuchElementException("Product not found: " + productCode));
            result.setProductFound(true);
            result.setProductName(pp.getProductName());
            result.setPassportStatus(pp.getStatus().name());

            // ----- LAYER 1: Digital Signature -----
            boolean sigValid = cryptoService.verify(pp.getProductHash(), pp.getDigitalSignature());
            result.setSignatureValid(sigValid);
            log.debug("Sig check for {}: {}", productCode, sigValid ? "PASS" : "FAIL");

            // ----- LAYER 2: Merkle Proof -----
            if (pp.getBatchId() != null && pp.getMerkleProof() != null) {
                MerkleBatch batch = batchRepo.findById(pp.getBatchId()).orElse(null);
                if (batch != null && batch.getMerkleRoot() != null) {
                    // Re-parse stored proof steps
                    List<MerkleTreeService.ProofStep> proof = objectMapper.readValue(
                            pp.getMerkleProof(),
                            new TypeReference<>() {}
                    );
                    // Re-verify against batch root
                    boolean merkleValid = merkleService.verifyProof(
                            pp.getProductHash(), proof, batch.getMerkleRoot()
                    );
                    result.setMerkleProofValid(merkleValid);
                    result.setBatchId(batch.getBatchCode());
                    result.setMerkleRoot(batch.getMerkleRoot());
                    log.debug("Merkle check for {}: {}", productCode, merkleValid ? "PASS" : "FAIL");

                    // ----- LAYER 3: Blockchain -----
                    if (batch.getStatus() == MerkleBatch.BatchStatus.ANCHORED) {
                        boolean onChain = blockchainService.verifyOnChain(
                                batch.getMerkleRoot(), batch.getBlockchainTxHash()
                        );
                        result.setBlockchainAnchored(onChain);
                        result.setBlockchainTxHash(batch.getBlockchainTxHash());
                        result.setBlockchainNetwork(batch.getBlockchainNetwork());
                        log.debug("Blockchain check for {}: {}", productCode, onChain ? "PASS" : "NOT YET");
                    } else {
                        result.setBlockchainAnchored(false);
                        result.setBlockchainMessage("Batch not yet anchored to blockchain (status: " 
                                                    + batch.getStatus() + ")");
                    }
                }
            } else {
                result.setMerkleProofValid(false);
                result.setMerkleMessage("Product not yet added to a Merkle batch");
            }

        } catch (NoSuchElementException e) {
            result.setProductFound(false);
            result.setError("Product not found in database");
        } catch (Exception e) {
            result.setError("Verification error: " + e.getMessage());
            log.error("Verification failed for {}: {}", productCode, e.getMessage());
        }

        // Overall verdict
        result.setOverallValid(
            result.isProductFound() &&
            result.isSignatureValid() &&
            result.isMerkleProofValid()
            // Note: blockchain is optional for OFFLINE verification
        );

        log.info("Verification complete for {}: {}", productCode, 
                 result.isOverallValid() ? "AUTHENTIC" : "FAILED");
        return result;
    }

    // ---- VerificationResult ----

    @lombok.Data
    public static class VerificationResult {
        private final String productCode;
        private boolean productFound;
        private boolean signatureValid;
        private boolean merkleProofValid;
        private boolean blockchainAnchored;
        private boolean overallValid;

        private String productName;
        private String passportStatus;
        private String batchId;
        private String merkleRoot;
        private String blockchainTxHash;
        private String blockchainNetwork;
        private String merkleMessage;
        private String blockchainMessage;
        private String error;

        public String getSummary() {
            if (!productFound) return "PRODUCT_NOT_FOUND";
            if (!signatureValid) return "SIGNATURE_INVALID";
            if (!merkleProofValid) return "MERKLE_PROOF_INVALID";
            if (overallValid && blockchainAnchored) return "FULLY_VERIFIED";
            if (overallValid) return "VERIFIED_NOT_YET_ANCHORED";
            return "VERIFICATION_FAILED";
        }
    }
}
