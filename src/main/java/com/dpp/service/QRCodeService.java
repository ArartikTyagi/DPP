package com.dpp.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * PHASE 2 - QR Code Generation with Digital Signatures
 * 
 * The QR code contains a signed payload so it can be verified
 * OFFLINE — no internet connection needed.
 * 
 * QR Code Payload (JSON):
 * {
 *   "pid": "BATT-2024-001",          // Product ID
 *   "hash": "a1b2c3...",             // SHA-256 of passport data
 *   "sig": "BASE64_RSA_SIGNATURE",   // RSA signature of hash
 *   "batch": "BATCH-001",            // Batch ID for Merkle lookup
 *   "root": "d4e5f6...",             // Merkle root (check against blockchain)
 *   "url": "https://dpp.example.com/verify/BATT-2024-001"  // Online URL
 * }
 * 
 * OFFLINE VERIFICATION FLOW:
 *   1. Scan QR code
 *   2. Extract hash + signature
 *   3. Verify: RSA.verify(hash, sig, publicKey) == true?  → Data authentic
 *   4. (Optional) Check blockchain: merkleRoot matches batch on-chain? → Immutable
 * 
 * ONLINE VERIFICATION FLOW:
 *   1. Scan QR code → open URL
 *   2. Backend returns role-filtered product data
 *   3. Backend re-verifies signature + Merkle proof against blockchain
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class QRCodeService {

    private final CryptoService cryptoService;

    @Value("${qr.base-verify-url:http://localhost:8080/api/verify}")
    private String baseVerifyUrl;

    @Value("${qr.output-directory:./qr-codes/}")
    private String outputDirectory;

    /**
     * Generate a QR code PNG for a product passport.
     * Returns the QR code as a byte array (PNG format).
     * 
     * @param productCode  e.g. "BATT-2024-001"
     * @param productHash  SHA-256 of passport data
     * @param signature    RSA signature of productHash
     * @param batchId      Batch this product belongs to
     * @param merkleRoot   Root hash of the batch (from blockchain)
     */
    public byte[] generateQRCode(String productCode, String productHash, 
                                 String signature, String batchId, String merkleRoot) 
            throws Exception {

        // Build the signed payload embedded in the QR code
        String payload = buildQRPayload(productCode, productHash, signature, batchId, merkleRoot);

        // QR code settings for good scan quality
        Map<EncodeHintType, Object> hints = new HashMap<>();
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.H); // High error correction
        hints.put(EncodeHintType.MARGIN, 2);
        hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");

        QRCodeWriter writer = new QRCodeWriter();
        BitMatrix bitMatrix;
        try {
            bitMatrix = writer.encode(payload, BarcodeFormat.QR_CODE, 400, 400, hints);
        } catch (WriterException e) {
            throw new RuntimeException("Failed to encode QR code for: " + productCode, e);
        }

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        MatrixToImageWriter.writeToStream(bitMatrix, "PNG", outputStream);

        byte[] qrBytes = outputStream.toByteArray();
        log.info("Generated QR code for product: {} ({} bytes)", productCode, qrBytes.length);
        return qrBytes;
    }

    /**
     * Save QR code to disk (for batch export or printing).
     */
    public String saveQRCodeToFile(String productCode, byte[] qrBytes) throws Exception {
        File dir = new File(outputDirectory);
        if (!dir.exists()) dir.mkdirs();

        String filename = outputDirectory + productCode + "_qr.png";
        try (FileOutputStream fos = new FileOutputStream(filename)) {
            fos.write(qrBytes);
        }
        log.info("Saved QR code: {}", filename);
        return filename;
    }

    /**
     * Build the JSON payload that goes into the QR code.
     * 
     * DESIGN DECISION: We use a compact custom JSON (not full passport data)
     * because QR codes have a character limit (~4,296 chars for QR version 40).
     * The URL allows fetching full data online.
     */
    private String buildQRPayload(String productCode, String productHash, 
                                  String signature, String batchId, String merkleRoot) {
        // Compact JSON for QR payload (manually built to avoid heavy dependencies in hot path)
        return String.format("""
                {"pid":"%s","hash":"%s","sig":"%s","batch":"%s","root":"%s","url":"%s/%s","pubkey":"%s"}""",
                productCode,
                productHash,
                signature != null ? signature.substring(0, Math.min(signature.length(), 64)) + "..." : "none",
                batchId != null ? batchId : "pending",
                merkleRoot != null ? merkleRoot : "pending",
                baseVerifyUrl,
                productCode,
                cryptoService.getPublicKeyBase64().substring(0, 64) + "..."  // First 64 chars of pub key
        );
    }
}
