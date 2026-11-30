package com.bloxbean.cardano.yaci.store.transaction.storage.impl.repository;

import com.bloxbean.cardano.yaci.store.transaction.storage.impl.model.TxnEntity;
import jakarta.persistence.QueryHint;
import org.hibernate.jpa.HibernateHints;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.stereotype.Repository;

import java.math.BigInteger;
import java.util.List;
import java.util.Optional;

@Repository
public interface TxnEntityRepository extends JpaRepository<TxnEntity, String> {

    // Claim the earliest position under the row lock before Hibernate writes the mapped payload.
    @Modifying
    @QueryHints(@QueryHint(name = HibernateHints.HINT_FLUSH_MODE, value = "COMMIT"))
    @Query("""
            insert into TxnEntity as stored (txHash, slot, txIndex)
            values (:hash, :slot, :index)
            on conflict (txHash) do update set slot = excluded.slot, txIndex = excluded.txIndex
            where stored.slot is null or stored.slot > excluded.slot or
                  (stored.slot = excluded.slot and (stored.txIndex is null or stored.txIndex >= excluded.txIndex))
            """)
    int claimPosition(String hash, Long slot, Integer index);

    Optional<TxnEntity> findByTxHash(String txHash);
    List<TxnEntity> findAllByBlockHash(String blockHash);
    List<TxnEntity> findAllByBlockNumber(Long blockNumber);

    @Query("select sum(t.fee) from TxnEntity t where t.epoch = :epoch")
    BigInteger getTotalFee(long epoch);

    @Query("select sum(t.treasuryDonation) from TxnEntity t where t.epoch = :epoch and t.treasuryDonation is not null")
    BigInteger getTotalDonation(long epoch);

    int deleteBySlotGreaterThan(Long slot);
}
