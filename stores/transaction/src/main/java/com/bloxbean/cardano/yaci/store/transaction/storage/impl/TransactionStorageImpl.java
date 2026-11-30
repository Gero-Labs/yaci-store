package com.bloxbean.cardano.yaci.store.transaction.storage.impl;

import com.bloxbean.cardano.yaci.store.plugin.aspect.Plugin;
import com.bloxbean.cardano.yaci.store.transaction.domain.Txn;
import com.bloxbean.cardano.yaci.store.transaction.storage.TransactionStorage;
import com.bloxbean.cardano.yaci.store.transaction.storage.impl.mapper.TxnMapper;
import com.bloxbean.cardano.yaci.store.transaction.storage.impl.model.TxnEntity;
import com.bloxbean.cardano.yaci.store.transaction.storage.impl.repository.TxnEntityRepository;
import lombok.RequiredArgsConstructor;
import org.jooq.DSLContext;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

import static com.bloxbean.cardano.yaci.store.transaction.jooq.Tables.TRANSACTION;

@RequiredArgsConstructor
public class TransactionStorageImpl implements TransactionStorage {
    private static final int PAYLOAD_BATCH_SIZE = 500;
    private final static String PLUGIN_TRANSACTION_SAVE = "transaction.save";

    private final TxnEntityRepository txnEntityRepository;
    private final TxnMapper mapper;
    private final DSLContext dsl;

    @Override
    @Plugin(key = PLUGIN_TRANSACTION_SAVE)
    @Transactional
    public void saveAll(List<Txn> txnList) {
        if (txnList.isEmpty()) {
            return;
        }
        // Flush prior work once before issuing the placement queries in this transaction.
        txnEntityRepository.flush();
        var accepted = new ArrayList<TxnEntity>(txnList.size());
        for (Txn txn : txnList) {
            if (txnEntityRepository.claimPosition(txn.getTxHash(), txn.getSlot(), txn.getTxIndex()) > 0) {
                accepted.add(mapper.toTxnEntity(txn));
            }
        }
        for (int start = 0; start < accepted.size(); start += PAYLOAD_BATCH_SIZE) {
            var batch = accepted.subList(start, Math.min(start + PAYLOAD_BATCH_SIZE, accepted.size()));
            // Preload the claimed rows so Hibernate can merge all payloads without a select per row.
            txnEntityRepository.findAllById(batch.stream().map(TxnEntity::getTxHash).toList());
            txnEntityRepository.saveAll(batch);
        }
    }

    @Override
    @Transactional
    public int deleteBySlotGreaterThan(long slot) {
        return txnEntityRepository.deleteBySlotGreaterThan(slot);
    }

    @Override
    @Transactional
    public int deleteBySlotLessThan(long slot) {
        return dsl.deleteFrom(TRANSACTION)
                .where(TRANSACTION.SLOT.lessThan(slot))
                .execute();
    }
}
