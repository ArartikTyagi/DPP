package com.dpp.service;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.security.*;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * PHASE 1 & 2 - Cryptographic Service
 * 
 * Manages RSA key pair for digitally signing product passport hashes.
 * This enables OFFLINE VERIFICATION — a QR code scanner can verify
 * authenticity using the manufacturer's public key without internet.
 * 
 * Key usage:
 *   - Private key (manufacturer keeps secret): Signs the product hash
 *   - Public key (distributed freely / embedded in QR): Verifies signature
 * 
 * Why RSA + SHA-256 (instead of ECDSA):
 *   - RSA-2048 is easier to understand for academic paper
 *   - Java standard library support (no external dependencies)
 *   - ECDSA migration path is trivial (switch algorithm to "SHA256withECDSA")
 */
@Service
@Slf4j
public class CryptoService {

    @Value("${crypto.key-store-path:./keystore/dpp-keys.jks}")
    private String keyStorePath;

    private PrivateKey privateKey;
    private PublicKey publicKey;

    @PostConstruct
    public void initialize() {
        try {
            File keyDir = new File("./keystore");
            if (!keyDir.exists()) keyDir.mkdirs();

            File privFile = new File("./keystore/private.key");
            File pubFile = new File("./keystore/public.key");

            if (privFile.exists() && pubFile.exists()) {
                loadKeys(privFile, pubFile);
                log.info("Loaded existing RSA key pair from keystore");
            } else {
                generateAndSaveKeys(privFile, pubFile);
                log.info("Generated new RSA-2048 key pair and saved to keystore");
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed to initialize crypto service", e);
        }
    }

    /**
     * Sign a hash (or any string) with the manufacturer's private key.
     * Returns Base64-encoded signature.
     */
    public String sign(String data) throws Exception {
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(privateKey);
        signer.update(data.getBytes("UTF-8"));
        byte[] signatureBytes = signer.sign();
        return Base64.getEncoder().encodeToString(signatureBytes);
    }

    /**
     * Verify a signature using the public key.
     * Used during QR code scan verification (works OFFLINE!).
     * 
     * @param data      Original data that was signed (product hash)
     * @param signature Base64-encoded signature from QR code
     */
    public boolean verify(String data, String signature) {
        try {
            Signature verifier = Signature.getInstance("SHA256withRSA");
            verifier.initVerify(publicKey);
            verifier.update(data.getBytes("UTF-8"));
            byte[] sigBytes = Base64.getDecoder().decode(signature);
            return verifier.verify(sigBytes);
        } catch (Exception e) {
            log.error("Signature verification failed: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Get the Base64-encoded public key for embedding in QR codes
     * or distributing to verifiers.
     */
    public String getPublicKeyBase64() {
        return Base64.getEncoder().encodeToString(publicKey.getEncoded());
    }

    // ---- Private helpers ----

    private void generateAndSaveKeys(File privFile, File pubFile) throws Exception {
        KeyPairGenerator keyGen = KeyPairGenerator.getInstance("RSA");
        keyGen.initialize(2048, new SecureRandom());
        KeyPair pair = keyGen.generateKeyPair();

        this.privateKey = pair.getPrivate();
        this.publicKey = pair.getPublic();

        try (FileOutputStream privOut = new FileOutputStream(privFile)) {
            privOut.write(privateKey.getEncoded());
        }
        try (FileOutputStream pubOut = new FileOutputStream(pubFile)) {
            pubOut.write(publicKey.getEncoded());
        }
    }

    private void loadKeys(File privFile, File pubFile) throws Exception {
        KeyFactory keyFactory = KeyFactory.getInstance("RSA");

        byte[] privBytes = new FileInputStream(privFile).readAllBytes();
        this.privateKey = keyFactory.generatePrivate(new PKCS8EncodedKeySpec(privBytes));

        byte[] pubBytes = new FileInputStream(pubFile).readAllBytes();
        this.publicKey = keyFactory.generatePublic(new X509EncodedKeySpec(pubBytes));
    }
}
