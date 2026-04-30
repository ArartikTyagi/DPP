# DPP
# Digital Product Passport Generator — Complete Implementation Guide

> **Project Type:** Capstone / Research Paper  
> **Java Level:** Intermediate (Swing/JDBC experience sufficient)  
> **Timeline:** 12 weeks (4 phases)  
> **Stack:** Java 17, Spring Boot 3, PostgreSQL, Web3j, ZXing (QR), JWT

---

## Project File Structure

```
digital-product-passport/
├── pom.xml                                          ← Maven dependencies
├── Dockerfile                                       ← Docker container
├── docker-compose.yml                               ← Full stack (DB + App)
├── init.sql                                         ← DB init script
└── src/
    ├── main/
    │   ├── java/com/dpp/
    │   │   ├── DppApplication.java                  ← Entry point
    │   │   ├── entity/
    │   │   │   ├── ProductPassport.java             ← Core data model
    │   │   │   ├── MerkleBatch.java                 ← Batch for blockchain
    │   │   │   └── User.java                        ← User with roles
    │   │   ├── repository/
    │   │   │   ├── ProductPassportRepository.java
    │   │   │   ├── MerkleBatchRepository.java
    │   │   │   └── UserRepository.java
    │   │   ├── service/
    │   │   │   ├── MerkleTreeService.java           ← ★ CORE NOVELTY
    │   │   │   ├── ProductPassportService.java      ← Business logic
    │   │   │   ├── CryptoService.java               ← RSA signing
    │   │   │   ├── QRCodeService.java               ← QR generation
    │   │   │   ├── BlockchainService.java           ← Web3j + Polygon
    │   │   │   └── VerificationService.java         ← 3-layer verify
    │   │   ├── controller/
    │   │   │   ├── AuthController.java              ← Login/Register
    │   │   │   ├── PassportController.java          ← CRUD + QR
    │   │   │   ├── BatchController.java             ← Batch management
    │   │   │   └── VerificationController.java      ← Public verify
    │   │   ├── dto/
    │   │   │   ├── CreatePassportRequest.java
    │   │   │   ├── PassportResponse.java            ← Role-filtered response
    │   │   │   ├── LoginRequest.java
    │   │   │   ├── RegisterRequest.java
    │   │   │   └── JwtResponse.java
    │   │   ├── security/
    │   │   │   ├── JwtUtils.java
    │   │   │   ├── JwtAuthFilter.java
    │   │   │   └── UserDetailsServiceImpl.java
    │   │   └── config/
    │   │       ├── SecurityConfig.java
    │   │       └── DataSeeder.java
    │   └── resources/
    │       └── application.properties
    └── test/
        └── java/com/dpp/service/
            └── MerkleTreeServiceTest.java
```

---

## PHASE 1 (Weeks 1–4): Foundation

### Step 1 — Prerequisites

Install these before starting:

| Tool | Download | Purpose |
|------|----------|---------|
| JDK 17 | https://adoptium.net | Java runtime |
| Maven 3.9+ | https://maven.apache.org | Build tool |
| PostgreSQL 15 | https://postgresql.org | Database |
| Docker Desktop | https://docker.com | Easy DB + full stack |
| IntelliJ IDEA | https://jetbrains.com | Recommended IDE |
| Postman | https://postman.com | API testing |

### Step 2 — Database Setup (2 options)

**Option A — Docker (easiest, recommended):**
```bash
# Start only the PostgreSQL container
docker-compose up -d postgres

# Verify it's running
docker ps  # Should show dpp-postgres
```

**Option B — Manual PostgreSQL:**
```sql
-- Run in pgAdmin or psql
CREATE DATABASE dpp_db;
CREATE USER dpp_user WITH PASSWORD 'dpp_password';
GRANT ALL PRIVILEGES ON DATABASE dpp_db TO dpp_user;
```

### Step 3 — Run the Application

```bash
# Clone / set up project directory
cd digital-product-passport

# Build (first time downloads dependencies ~2 min)
mvn clean compile

# Run
mvn spring-boot:run
```

Expected console output:
```
╔══════════════════════════════════════════════════════╗
║     Digital Product Passport Generator v1.0          ║
║     Running on http://localhost:8080                  ║
╚══════════════════════════════════════════════════════╝
```

### Step 4 — Run Unit Tests

```bash
mvn test
```

All 8 MerkleTreeServiceTest tests should pass. These tests validate your core novelty:
- SHA-256 hashing is deterministic
- Merkle tree builds correctly from 4 leaves
- Proof generation and verification works
- Tampered data fails verification

### Step 5 — Test Phase 1 APIs with Postman

**Register a manufacturer account:**
```http
POST http://localhost:8080/api/auth/register
Content-Type: application/json

{
  "username": "acme_mfg",
  "email": "ops@acme.com",
  "password": "secure123",
  "organizationName": "ACME Electronics",
  "roles": ["ROLE_MANUFACTURER"]
}
```

**Login to get JWT token:**
```http
POST http://localhost:8080/api/auth/login
Content-Type: application/json

{
  "username": "manufacturer",
  "password": "mfg123"
}
```
Copy the `token` from the response. Use it in all subsequent requests as:
`Authorization: Bearer <token>`

**Create a product passport (manufacturer only):**
```http
POST http://localhost:8080/api/passports
Authorization: Bearer <token>
Content-Type: application/json

{
  "productCode": "BATT-2024-001",
  "productName": "LiFePO4 Battery Pack 100Ah",
  "category": "BATTERY",
  "manufacturerName": "ACME Electronics",
  "manufacturerCountry": "Germany",
  "manufacturedAt": "2024-01-15T10:00:00",
  "expiresAt": "2034-01-15T10:00:00",
  "materials": "[{\"name\":\"Lithium Iron Phosphate\",\"percentage\":35.5,\"origin\":\"Chile\"},{\"name\":\"Aluminum\",\"percentage\":20.0,\"origin\":\"Germany\"}]",
  "hazardousSubstances": "[{\"substance\":\"Lithium\",\"threshold\":\"<1%\",\"regulation\":\"RoHS\"}]",
  "carbonFootprintKgCo2": 125.5,
  "carbonMethodology": "ISO 14067:2018",
  "recycledContentPercentage": 28.5,
  "recyclabilityScore": "A",
  "repairabilityScore": 8,
  "repairManualUrl": "https://acme.com/manuals/BATT-2024-001",
  "disassemblyInstructions": "[{\"step\":1,\"action\":\"Remove 6x M4 screws\"},{\"step\":2,\"action\":\"Disconnect BMS connector\"},{\"step\":3,\"action\":\"Separate cells for recycling\"}]",
  "disassemblyTime": "45 minutes",
  "toolsRequired": "[\"Torx T20 screwdriver\",\"Multimeter\",\"Insulated gloves\"]",
  "supplyChainEvents": "[{\"event\":\"RAW_MATERIAL\",\"location\":\"Atacama Desert, Chile\",\"date\":\"2023-10-01\"},{\"event\":\"CELL_MANUFACTURING\",\"location\":\"Dresden, Germany\",\"date\":\"2023-11-15\"},{\"event\":\"PACK_ASSEMBLY\",\"location\":\"Berlin, Germany\",\"date\":\"2024-01-10\"}]",
  "certifications": "[{\"type\":\"CE\",\"issuedBy\":\"TÜV Rheinland\",\"issuedDate\":\"2024-01-01\",\"validUntil\":\"2027-01-01\"},{\"type\":\"RoHS\",\"issuedBy\":\"EU\",\"validUntil\":\"2027-01-01\"}]"
}
```
Note the `id` from the response — you'll need it for the next step.

**Hash the passport:**
```http
POST http://localhost:8080/api/passports/{id}/hash
Authorization: Bearer <token>
```
This computes SHA-256 and RSA signature. Status changes from `DRAFT` → `HASHED`.

**View as consumer (no auth needed):**
```http
GET http://localhost:8080/api/passports/BATT-2024-001
```
Returns only: materials, carbon footprint, repairability. **No disassembly data, no audit trail.**

**View as recycler:**
```http
GET http://localhost:8080/api/passports/BATT-2024-001
Authorization: Bearer <recycler_token>
```
Returns: consumer fields + disassembly instructions + tools required.

---

## PHASE 2 (Weeks 5–8): Blockchain + QR Codes

### Step 6 — Create a Merkle Batch

```http
POST http://localhost:8080/api/batches/create
Authorization: Bearer <manufacturer_token>
Content-Type: application/json

{
  "passportIds": ["<passport-uuid-1>", "<passport-uuid-2>", "<passport-uuid-3>"]
}
```

Response includes the Merkle root hash computed over all passport hashes.

### Step 7 — Close the Batch

```http
POST http://localhost:8080/api/batches/{batchId}/close
Authorization: Bearer <manufacturer_token>
```

### Step 8 — Anchor to Blockchain (Simulation Mode)

```http
POST http://localhost:8080/api/batches/{batchId}/anchor
Authorization: Bearer <admin_token>
```

In simulation mode (`blockchain.enabled=false`), this generates a fake tx hash.  
The response shows `"blockchainNetwork": "simulation"`.

**For REAL blockchain anchoring (optional):**
1. Get free test MATIC from https://faucet.polygon.technology/
2. Export wallet private key from MetaMask
3. In `application.properties`:
   ```
   blockchain.enabled=true
   blockchain.private-key=YOUR_PRIVATE_KEY
   ```
4. Verify your tx on https://mumbai.polygonscan.com/

### Step 9 — Generate and Download QR Code

```http
GET http://localhost:8080/api/passports/BATT-2024-001/qr
```
Returns a 400×400 PNG file. Open it with any QR scanner app to see the signed payload.

### Step 10 — Verify a Product (Public API)

```http
GET http://localhost:8080/api/verify/BATT-2024-001
```

Expected response:
```json
{
  "productCode": "BATT-2024-001",
  "productName": "LiFePO4 Battery Pack 100Ah",
  "overallValid": true,
  "signatureValid": true,
  "merkleProofValid": true,
  "blockchainAnchored": true,
  "summary": "FULLY_VERIFIED",
  "batchId": "BATCH-...",
  "merkleRoot": "a1b2c3...",
  "blockchainNetwork": "simulation"
}
```

---

## PHASE 3 (Weeks 9–10): Role-Based Views

The role-based data slicing is already fully implemented in `PassportResponse.fromPassport()`.

### Role Access Matrix

| Field | Consumer | Recycler | Regulator | Manufacturer |
|-------|----------|----------|-----------|--------------|
| Product name, category | ✓ | ✓ | ✓ | ✓ |
| Materials, carbon footprint | ✓ | ✓ | ✓ | ✓ |
| Recyclability, repairability score | ✓ | ✓ | ✓ | ✓ |
| Product hash (for verification) | ✓ | ✓ | ✓ | ✓ |
| Disassembly instructions | ✗ | ✓ | ✓ | ✓ |
| Tools required | ✗ | ✓ | ✓ | ✓ |
| Supply chain audit trail | ✗ | ✗ | ✓ | ✓ |
| Certifications (full) | ✗ | ✗ | ✓ | ✓ |
| Digital signature | ✗ | ✗ | ✓ | ✓ |
| Merkle proof | ✗ | ✗ | ✓ | ✓ |

### Demo with 3 laptops (for university presentation)

On **Laptop 1 (Supplier):** Run the app, log in as `manufacturer`, create passports.

On **Laptop 2 (Recycler):** Run Postman, log in as `recycler`, GET passport → sees disassembly data.

On **Laptop 3 (Regulator):** Run Postman, log in as `regulator`, GET passport → sees full audit trail.

Scan the QR code from Laptop 1 on a smartphone → sees consumer view (no disassembly, no audit).

---

## PHASE 4 (Weeks 11–12): Docker + Polish

### Full Stack with Docker

```bash
# Build and start everything
docker-compose up --build

# App runs at http://localhost:8080
# PostgreSQL at localhost:5432
```

### Stopping

```bash
docker-compose down        # Stop containers (data preserved)
docker-compose down -v     # Stop + delete all data (fresh start)
```

---

## Common Errors & Fixes

| Error | Cause | Fix |
|-------|-------|-----|
| `Connection refused` on port 5432 | PostgreSQL not running | Run `docker-compose up -d postgres` |
| `Username already taken` | Seeder ran twice | `docker-compose down -v` then restart |
| `Passport already hashed` | Tried to hash twice | Only DRAFT passports can be hashed |
| `No leaf hashes` in batch | Passports not hashed yet | Call `POST /api/passports/{id}/hash` first |
| `JWT expired` | Token older than 24 hours | Log in again to get a fresh token |
| QR code is blank | Product not hashed | Hash the passport before generating QR |

---

## Research Paper Contributions

When writing your IEEE/ACM paper, highlight these three novel contributions:

**Contribution 1 — Hierarchical Hash Tree for Batch-Level Anchoring**
> `MerkleTreeService.buildTree()` + `MerkleBatch` entity.  
> Reduces blockchain transactions from N (per product) to 1 (per batch).  
> Cost reduction: ~99% vs per-item anchoring.

**Contribution 2 — Offline QR Verification Protocol**
> `QRCodeService` + `CryptoService.verify()`.  
> RSA signature in QR code allows authenticity check without internet.  
> `VerificationService.verify()` shows the 3-layer verification flow.

**Contribution 3 — Role-Based Data Slicing**
> `PassportResponse.fromPassport(pp, role)`.  
> Same database, different views per stakeholder — privacy-preserving by design.  
> Compliant with EU data minimization principles (GDPR Art. 5).

---

## API Quick Reference

| Method | Endpoint | Auth | Description |
|--------|----------|------|-------------|
| POST | `/api/auth/register` | None | Register user |
| POST | `/api/auth/login` | None | Login, get JWT |
| POST | `/api/passports` | MANUFACTURER | Create passport |
| GET | `/api/passports` | Any | List all (role-filtered) |
| GET | `/api/passports/{code}` | Any | Get passport (role-filtered) |
| POST | `/api/passports/{id}/hash` | MANUFACTURER | Compute SHA-256 + sign |
| GET | `/api/passports/{code}/qr` | None | Download QR PNG |
| GET | `/api/passports/search?q=` | Any | Search |
| POST | `/api/batches/create` | MANUFACTURER | Build Merkle batch |
| POST | `/api/batches/{id}/close` | MANUFACTURER | Finalize batch |
| POST | `/api/batches/{id}/anchor` | ADMIN | Anchor to blockchain |
| GET | `/api/verify/{code}` | None | 3-layer verification |
| POST | `/api/verify/batch` | None | Bulk verify |
