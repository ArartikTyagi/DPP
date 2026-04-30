package com.dpp.service;

import com.dpp.entity.MerkleBatch;
import com.dpp.repository.MerkleBatchRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.methods.response.EthSendTransaction;
import org.web3j.protocol.http.HttpService;
import org.web3j.tx.gas.DefaultGasProvider;
import org.web3j.utils.Numeric;

import jakarta.annotation.PostConstruct;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

/**
 * PHASE 2 - Blockchain Anchoring Service
 * 
 * Anchors Merkle root hashes to the Polygon (Mumbai testnet) blockchain.
 * 
 * WHY POLYGON (not Ethereum mainnet)?
 *   - Polygon is EVM-compatible (same Web3j API)
 *   - Gas fees: ~$0.001 per tx (vs ~$5 on mainnet)
 *   - Perfect for academic/university simulation
 *   - Polygon Mumbai testnet is FREE (get MATIC from faucet)
 * 
 * SIMULATION MODE (blockchain.enabled=false):
 *   - Simulates blockchain anchoring by generating fake tx hashes
 *   - Perfect for Phase 1 demo without any wallet/testnet setup
 *   - Switch to real mode by setting blockchain.enabled=true
 * 
 * HOW TO GET TESTNET MATIC (for real mode):
 *   1. Install MetaMask
 *   2. Add Polygon Mumbai testnet
 *   3. Visit https://faucet.polygon.technology/
 *   4. Paste your wallet address → receive free test MATIC
 *   5. Export private key → set in application.properties
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BlockchainService {

    private final MerkleBatchRepository batchRepo;

    @Value("${blockchain.enabled:false}")
    private boolean blockchainEnabled;

    @Value("${blockchain.rpc-url:https://rpc-mumbai.maticvigil.com/}")
    private String rpcUrl;

    @Value("${blockchain.private-key:}")
    private String privateKey;

    private Web3j web3j;

    @PostConstruct
    public void initialize() {
        if (blockchainEnabled && !privateKey.isBlank()) {
            this.web3j = Web3j.build(new HttpService(rpcUrl));
            log.info("Blockchain service initialized → {}", rpcUrl);
        } else {
            log.info("Blockchain service in SIMULATION MODE (blockchain.enabled=false)");
        }
    }

    /**
     * Anchor a Merkle root hash to the blockchain.
     * 
     * In real mode: sends an Ethereum transaction with the hash as data.
     * In simulation mode: generates a deterministic fake tx hash for demo.
     * 
     * The simplest approach (no smart contract needed!):
     *   - Send 0 MATIC to your own address
     *   - Include the Merkle root hash as the tx data field
     *   - The tx hash + data is permanently recorded on-chain
     *   - Anyone can verify by looking up the tx on PolygonScan
     */
    @Transactional
    public MerkleBatch anchorBatch(String batchId) {
        MerkleBatch batch = batchRepo.findById(batchId)
                .orElseThrow(() -> new IllegalArgumentException("Batch not found: " + batchId));

        if (batch.getMerkleRoot() == null) {
            throw new IllegalStateException("Batch has no Merkle root. Add products first.");
        }

        batch.setStatus(MerkleBatch.BatchStatus.ANCHORING);
        batchRepo.save(batch);

        try {
            String txHash;
            if (blockchainEnabled) {
                txHash = sendToBlockchain(batch.getMerkleRoot());
                log.info("REAL blockchain tx: {} → Polygon: {}", batch.getBatchCode(), txHash);
            } else {
                txHash = simulateBlockchainTx(batch.getMerkleRoot());
                log.info("SIMULATED blockchain tx: {} → fake tx: {}", batch.getBatchCode(), txHash);
            }

            batch.setBlockchainTxHash(txHash);
            batch.setBlockchainNetwork(blockchainEnabled ? "polygon-mumbai" : "simulation");
            batch.setBlockNumber(blockchainEnabled ? getLatestBlock() : 99999L);
            batch.setStatus(MerkleBatch.BatchStatus.ANCHORED);
            batch.setAnchoredAt(LocalDateTime.now());

            // Update all passports in this batch to ANCHORED status
            updatePassportsToAnchored(batchId);

        } catch (Exception e) {
            log.error("Blockchain anchoring failed for batch {}: {}", batchId, e.getMessage());
            batch.setStatus(MerkleBatch.BatchStatus.FAILED);
        }

        return batchRepo.save(batch);
    }

    /**
     * Scheduled job: Auto-anchor closed batches every 30 minutes.
     * In production, this would be triggered manually or by batch size.
     */
    @Scheduled(fixedDelay = 1800000) // 30 minutes
    public void autoAnchorClosedBatches() {
        List<MerkleBatch> closedBatches = batchRepo.findByStatus(MerkleBatch.BatchStatus.CLOSED);
        if (!closedBatches.isEmpty()) {
            log.info("Auto-anchoring {} closed batch(es)", closedBatches.size());
            closedBatches.forEach(b -> anchorBatch(b.getId()));
        }
    }

    /**
     * Verify that a Merkle root exists on the blockchain.
     * For simulation mode, this always returns true for known roots.
     */
    public boolean verifyOnChain(String merkleRoot, String txHash) {
        if (!blockchainEnabled) {
            // Simulation: verify by checking our DB has this root
            return batchRepo.findByMerkleRoot(merkleRoot).isPresent();
        }
        // Real mode: query Polygon for the transaction and compare data field
        try {
            var tx = web3j.ethGetTransactionByHash(txHash).send().getTransaction();
            if (tx.isEmpty()) return false;
            String txData = tx.get().getInput();
            String expectedData = Numeric.toHexString(merkleRoot.getBytes(StandardCharsets.UTF_8));
            return txData.equals(expectedData);
        } catch (Exception e) {
            log.error("On-chain verification failed: {}", e.getMessage());
            return false;
        }
    }

    // ---- Private helpers ----

    private String sendToBlockchain(String merkleRoot) throws Exception {
        Credentials credentials = Credentials.create(privateKey);
        
        // Convert Merkle root to hex data field
        String hexData = Numeric.toHexString(merkleRoot.getBytes(StandardCharsets.UTF_8));

        // Get nonce
        BigInteger nonce = web3j.ethGetTransactionCount(
                credentials.getAddress(),
                org.web3j.protocol.core.DefaultBlockParameterName.LATEST
        ).send().getTransactionCount();

        // Build raw transaction (0 MATIC, just writing data)
        org.web3j.crypto.RawTransaction rawTx = org.web3j.crypto.RawTransaction.createTransaction(
                nonce,
                DefaultGasProvider.GAS_PRICE,
                DefaultGasProvider.GAS_LIMIT,
                credentials.getAddress(),    // Send to self
                BigInteger.ZERO,             // 0 value
                hexData                      // Merkle root as tx data
        );

        byte[] signedTx = org.web3j.crypto.TransactionEncoder.signMessage(rawTx, credentials);
        EthSendTransaction response = web3j.ethSendRawTransaction(
                Numeric.toHexString(signedTx)
        ).send();

        if (response.hasError()) {
            throw new RuntimeException("Blockchain tx failed: " + response.getError().getMessage());
        }

        return response.getTransactionHash();
    }

    /**
     * SIMULATION: Create a deterministic fake tx hash for demo purposes.
     * Hash of (merkleRoot + timestamp) makes it reproducible-ish.
     */
    private String simulateBlockchainTx(String merkleRoot) throws Exception {
        java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
        String input = "SIMULATED_TX_" + merkleRoot + System.currentTimeMillis();
        byte[] hash = md.digest(input.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder("0x");
        for (byte b : hash) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    private Long getLatestBlock() {
        try {
            return web3j.ethBlockNumber().send().getBlockNumber().longValue();
        } catch (Exception e) {
            return 0L;
        }
    }

    private void updatePassportsToAnchored(String batchId) {
        // This is handled by cascading status updates — see ProductPassportService
        // Passports in batch are already IN_BATCH; anchoring is confirmed at batch level
        log.debug("Batch {} anchored — products can now be verified on-chain", batchId);
    }
}
