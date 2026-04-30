package com.dpp.repository;

import com.dpp.entity.MerkleBatch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface MerkleBatchRepository extends JpaRepository<MerkleBatch, String> {

    Optional<MerkleBatch> findByMerkleRoot(String merkleRoot);

    List<MerkleBatch> findByStatus(MerkleBatch.BatchStatus status);

    // Find the currently open batch (there should only be one at a time)
    Optional<MerkleBatch> findFirstByStatusOrderByCreatedAtDesc(MerkleBatch.BatchStatus status);
}
