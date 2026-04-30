package com.dpp.service;

import com.dpp.dto.CreatePassportRequest;
import com.dpp.dto.PassportResponse;
import com.dpp.entity.MerkleBatch;
import com.dpp.entity.ProductPassport;
import com.dpp.repository.MerkleBatchRepository;
import com.dpp.repository.ProductPassportRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

/**
 * PHASE 1 - Core business service for product passports.
 * 
 * Flow:
 *   1. Create passport (status: DRAFT)
 *   2. Hash passport → compute SHA-256 of canonical JSON (status: HASHED)
 *   3. Add to batch → Merkle tree built over batch (status: IN_BATCH)
 *   4. Anchor batch → Merkle root sent to blockchain (status: ANCHORED)
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ProductPassportService {

    private final ProductPassportRepository passportRepo;
    private final MerkleBatchRepository batchRepo;
    private final MerkleTreeService merkleService;
    private final CryptoService cryptoService;

    // Sorted ObjectMapper for deterministic canonical JSON (critical for hashing!)
    private final ObjectMapper canonicalMapper = new ObjectMapper()
            .configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true);

    /**
     * STEP 1: Create a new Digital Product Passport
     */
    @Transactional
    public ProductPassport createPassport(CreatePassportRequest req) {
        if (passportRepo.existsByProductCode(req.getProductCode())) {
            throw new IllegalArgumentException("Product code already exists: " + req.getProductCode());
        }

        ProductPassport passport = ProductPassport.builder()
                .productCode(req.getProductCode())
                .productName(req.getProductName())
                .category(req.getCategory())
                .manufacturerName(req.getManufacturerName())
                .manufacturerCountry(req.getManufacturerCountry())
                .manufacturedAt(req.getManufacturedAt())
                .expiresAt(req.getExpiresAt())
                .materials(req.getMaterials())
                .hazardousSubstances(req.getHazardousSubstances())
                .carbonFootprintKgCo2(req.getCarbonFootprintKgCo2())
                .carbonMethodology(req.getCarbonMethodology())
                .recycledContentPercentage(req.getRecycledContentPercentage())
                .recyclabilityScore(req.getRecyclabilityScore())
                .repairabilityScore(req.getRepairabilityScore())
                .repairManualUrl(req.getRepairManualUrl())
                .spareParts(req.getSpareParts())
                .disassemblyInstructions(req.getDisassemblyInstructions())
                .disassemblyTime(req.getDisassemblyTime())
                .toolsRequired(req.getToolsRequired())
                .supplyChainEvents(req.getSupplyChainEvents())
                .certifications(req.getCertifications())
                .status(ProductPassport.PassportStatus.DRAFT)
                .build();

        passport = passportRepo.save(passport);
        log.info("Created passport DRAFT: {}", passport.getProductCode());
        return passport;
    }

    /**
     * STEP 2: Compute and store the passport's SHA-256 hash.
     * This fingerprints the product data. Any later change = different hash.
     */
    @Transactional
    public ProductPassport hashPassport(String passportId) throws Exception {
        ProductPassport passport = findById(passportId);

        if (passport.getStatus() != ProductPassport.PassportStatus.DRAFT) {
            throw new IllegalStateException("Passport already hashed. Current status: " + passport.getStatus());
        }

        // Build canonical JSON (sorted keys = deterministic output)
        String canonicalJson = buildCanonicalJson(passport);

        // SHA-256 hash
        String hash = merkleService.hashPassport(canonicalJson);

        // RSA digital signature (proves the manufacturer signed this data)
        String signature = cryptoService.sign(hash);

        passport.setProductHash(hash);
        passport.setDigitalSignature(signature);
        passport.setStatus(ProductPassport.PassportStatus.HASHED);

        passport = passportRepo.save(passport);
        log.info("Hashed passport: {} → {}", passport.getProductCode(), hash.substring(0, 16) + "...");
        return passport;
    }

    /**
     * STEP 3: Add hashed passports to a Merkle batch.
     * When enough passports are collected, the batch is closed and
     * the Merkle root is computed (ready for blockchain anchoring in Step 4).
     */
    @Transactional
    public MerkleBatch createOrUpdateBatch(List<String> passportIds) throws Exception {
        // Get or create an open batch
        MerkleBatch batch = batchRepo
                .findFirstByStatusOrderByCreatedAtDesc(MerkleBatch.BatchStatus.OPEN)
                .orElseGet(() -> {
                    String batchCode = "BATCH-" + System.currentTimeMillis();
                    return batchRepo.save(MerkleBatch.builder()
                            .batchCode(batchCode)
                            .status(MerkleBatch.BatchStatus.OPEN)
                            .productCount(0)
                            .build());
                });

        // Add passports to batch
        List<ProductPassport> passports = passportRepo.findAllById(passportIds);
        for (ProductPassport pp : passports) {
            if (pp.getStatus() != ProductPassport.PassportStatus.HASHED) {
                throw new IllegalStateException("Passport " + pp.getId() + " must be in HASHED state");
            }
            pp.setBatchId(batch.getId());
            pp.setStatus(ProductPassport.PassportStatus.IN_BATCH);
        }
        passportRepo.saveAll(passports);

        // Collect all hashes in this batch (ordered for deterministic tree)
        List<ProductPassport> allInBatch = passportRepo.findByBatchId(batch.getId());
        allInBatch.sort(Comparator.comparing(ProductPassport::getCreatedAt));
        List<String> leafHashes = allInBatch.stream()
                .map(ProductPassport::getProductHash)
                .toList();

        // Build Merkle tree
        MerkleTreeService.MerkleTree tree = merkleService.buildTree(leafHashes);

        // Generate and store Merkle proofs for each product
        for (ProductPassport pp : allInBatch) {
            List<MerkleTreeService.ProofStep> proof =
                    merkleService.generateProof(pp.getProductHash(), leafHashes);
            pp.setMerkleProof(canonicalMapper.writeValueAsString(proof));
        }
        passportRepo.saveAll(allInBatch);

        // Update batch with Merkle root
        batch.setMerkleRoot(tree.rootHash());
        batch.setProductCount(leafHashes.size());
        batch.setMerkleTreeJson(canonicalMapper.writeValueAsString(tree.levels()));

        batch = batchRepo.save(batch);
        log.info("Batch {} updated: {} products, root: {}", 
                 batch.getBatchCode(), leafHashes.size(), tree.rootHash().substring(0, 16) + "...");
        return batch;
    }

    /**
     * STEP 4: Close a batch and anchor its Merkle root to the blockchain.
     * (In Phase 1, this is SIMULATED. In Phase 2, uses Web3j.)
     */
    @Transactional
    public MerkleBatch closeBatch(String batchId) {
        MerkleBatch batch = batchRepo.findById(batchId)
                .orElseThrow(() -> new NoSuchElementException("Batch not found: " + batchId));

        batch.setStatus(MerkleBatch.BatchStatus.CLOSED);
        batch.setClosedAt(LocalDateTime.now());

        batch = batchRepo.save(batch);
        log.info("Batch {} closed with Merkle root: {}", batch.getBatchCode(), batch.getMerkleRoot());
        return batch;
    }

    /**
     * Role-aware passport retrieval.
     * Different roles see different fields (PHASE 3).
     * In Phase 1, always returns the full PassportResponse.
     */
    public PassportResponse getPassportByRole(String productCode, String role) {
        ProductPassport pp = passportRepo.findByProductCode(productCode)
                .orElseThrow(() -> new NoSuchElementException("Product not found: " + productCode));
        return PassportResponse.fromPassport(pp, role);
    }

    public ProductPassport findById(String id) {
        return passportRepo.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Passport not found: " + id));
    }

    public List<ProductPassport> findAll() {
        return passportRepo.findAll();
    }

    /**
     * Build a sorted, canonical JSON for hashing.
     * CRITICAL: Must be deterministic — same data must always produce same JSON.
     */
    private String buildCanonicalJson(ProductPassport pp) throws Exception {
        // Use a TreeMap for sorted keys
        Map<String, Object> fields = new TreeMap<>();
        fields.put("productCode", pp.getProductCode());
        fields.put("productName", pp.getProductName());
        fields.put("category", pp.getCategory());
        fields.put("manufacturerName", pp.getManufacturerName());
        fields.put("manufacturerCountry", pp.getManufacturerCountry());
        fields.put("manufacturedAt", pp.getManufacturedAt() != null ? pp.getManufacturedAt().toString() : null);
        fields.put("materials", pp.getMaterials());
        fields.put("hazardousSubstances", pp.getHazardousSubstances());
        fields.put("carbonFootprintKgCo2", pp.getCarbonFootprintKgCo2());
        fields.put("carbonMethodology", pp.getCarbonMethodology());
        fields.put("recycledContentPercentage", pp.getRecycledContentPercentage());
        fields.put("recyclabilityScore", pp.getRecyclabilityScore());
        fields.put("repairabilityScore", pp.getRepairabilityScore());
        fields.put("certifications", pp.getCertifications());
        // NOTE: Recycler/regulator-only fields are intentionally excluded here.
        // The hash covers the public compliance data only.
        return canonicalMapper.writeValueAsString(fields);
    }
}
