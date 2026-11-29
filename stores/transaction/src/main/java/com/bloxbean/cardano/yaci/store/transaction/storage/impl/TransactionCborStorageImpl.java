package com.bloxbean.cardano.yaci.store.transaction.storage.impl;

import com.bloxbean.cardano.yaci.store.transaction.domain.TxnCbor;
import com.bloxbean.cardano.yaci.store.transaction.storage.TransactionCborStorage;
import com.bloxbean.cardano.yaci.store.transaction.storage.impl.repository.TxnCborRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@RequiredArgsConstructor
@Slf4j
public class TransactionCborStorageImpl implements TransactionCborStorage {

    private final TxnCborRepository txnCborRepository;

    @Override
    @Transactional
    public void save(List<TxnCbor> txnCborList) {
        if (txnCborList == null || txnCborList.isEmpty()) {
            return;
        }

        var withBytes = txnCborList.stream()
                .filter(tx -> tx.getCborData() != null && tx.getCborData().length > 0)
                .toList();
        if (withBytes.isEmpty()) {
            return;
        }
        // A queued envelope must be visible to the first-slot check on the same hash.
        txnCborRepository.flush();
        for (TxnCbor tx : withBytes) {
            txnCborRepository.saveAtFirstSlot(tx.getTxHash(), tx.getCborData(), tx.getCborSize(), tx.getSlot());
        }
    }

    @Override
    @Transactional
    public int deleteBySlotGreaterThan(long slot) {
        return txnCborRepository.deleteBySlotGreaterThan(slot);
    }

    @Override
    @Transactional
    public int deleteBySlotLessThan(long slot) {
        return txnCborRepository.deleteBySlotLessThan(slot);
    }
}
