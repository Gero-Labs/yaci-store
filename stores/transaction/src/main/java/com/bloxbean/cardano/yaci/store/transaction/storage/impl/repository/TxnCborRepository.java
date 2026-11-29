package com.bloxbean.cardano.yaci.store.transaction.storage.impl.repository;

import com.bloxbean.cardano.yaci.store.transaction.storage.impl.model.TxnCborEntity;
import jakarta.persistence.QueryHint;
import org.hibernate.jpa.HibernateHints;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface TxnCborRepository extends JpaRepository<TxnCborEntity, String> {
    
    /**
     * Find transaction CBOR data by transaction hash
     */
    Optional<TxnCborEntity> findByTxHash(String txHash);

    @Modifying
    @QueryHints(@QueryHint(name = HibernateHints.HINT_FLUSH_MODE, value = "COMMIT"))
    @Query("""
            insert into TxnCborEntity as stored (txHash, cborData, cborSize, slot, createDateTime, updateDateTime)
            values (:hash, :bytes, :size, :slot, local datetime, local datetime)
            on conflict (txHash) do update set
                cborData = excluded.cborData, cborSize = excluded.cborSize,
                slot = excluded.slot, updateDateTime = excluded.updateDateTime
            where stored.slot >= excluded.slot
            """)
    void saveAtFirstSlot(String hash, byte[] bytes, Integer size, Long slot);

    /**
     * Delete transaction CBOR data by slot greater than specified value
     * Used for rollback handling
     */
    int deleteBySlotGreaterThan(long slot);

    /**
     * Delete transaction CBOR data by slot less than specified value
     * Used for pruning old data
     */
    int deleteBySlotLessThan(long slot);
}


