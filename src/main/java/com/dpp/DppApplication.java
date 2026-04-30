package com.dpp;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Digital Product Passport Generator
 * 
 * EU-compliant DPP system using hybrid blockchain + local hash chain.
 * Only Merkle root hashes are anchored to blockchain - reducing costs by 99%.
 *
 * Architecture:
 *   Manufacturer -> Spring Boot -> PostgreSQL + Merkle Engine -> Polygon (root hash only)
 *   Consumer/Recycler/Regulator -> QR Scan -> Role-based view
 */
@SpringBootApplication
@EnableScheduling
public class DppApplication {

    public static void main(String[] args) {
        SpringApplication.run(DppApplication.class, args);
        System.out.println("""
                ╔══════════════════════════════════════════════════════╗
                ║     Digital Product Passport Generator v1.0          ║
                ║     EU Regulation 2023/1542 Compliant                ║
                ║     Running on http://localhost:8080                  ║
                ╚══════════════════════════════════════════════════════╝
                """);
    }
}
