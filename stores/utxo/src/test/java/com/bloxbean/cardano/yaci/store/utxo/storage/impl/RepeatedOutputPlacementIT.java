package com.bloxbean.cardano.yaci.store.utxo.storage.impl;

import com.bloxbean.cardano.yaci.store.common.domain.AddressUtxo;
import com.bloxbean.cardano.yaci.store.common.domain.TxInput;
import com.bloxbean.cardano.yaci.store.events.EventMetadata;
import com.bloxbean.cardano.yaci.store.events.internal.CommitEvent;
import com.bloxbean.cardano.yaci.store.utxo.UtxoStoreProperties;
import com.bloxbean.cardano.yaci.store.utxo.storage.UtxoStorage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigInteger;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:repeat_outputs")
class RepeatedOutputPlacementIT {
    @Autowired UtxoStorage outputs;
    @Autowired UtxoStoreProperties properties;
    @Autowired JdbcTemplate sql;
    @Autowired PlatformTransactionManager transactionManager;

    @BeforeEach
    void enableUnspentFromGenesis() {
        properties.setUnspentTableEnabled(true);
        properties.setUnspentTableBackfillAtTip(false);
    }

    @Test
    void aRepeatedOutputUsesItsFirstSlotAndIndexInTheCacheAndBothTables() {
        String hash = "a1".repeat(32);
        AddressUtxo first = output(hash, 100, 236);
        AddressUtxo later = output(hash, 101, 0);
        outputs.saveUnspent(List.of(later, first, output(hash, 100, 237), later));
        assertThat(outputs.findById(hash, 0).orElseThrow().getTxIndex()).isEqualTo(236);
        commit(101);

        assertThat(sql.queryForObject("select tx_index from address_utxo where tx_hash=? and slot=100",
                Integer.class, hash)).isEqualTo(236);
        assertThat(sql.queryForObject("select tx_index from address_utxo_unspent where tx_hash=? and slot=100",
                Integer.class, hash)).isEqualTo(236);
    }

    @Test
    void deliveryAfterAnInterveningSpendDoesNotPutTheOutputBackInTheUnspentTable() {
        String hash = "b2".repeat(32);
        outputs.saveUnspent(List.of(output(hash, 200, 236)));
        commit(200);
        outputs.saveSpent(List.of(TxInput.builder().txHash(hash).outputIndex(0).spentAtSlot(201L)
                .spentAtBlock(201L).spentAtBlockHash("block201").spentTxHash("cd".repeat(32)).build()));
        commit(201);
        outputs.saveUnspent(List.of(output(hash, 202, 0)));
        commit(202);

        assertThat(sql.queryForObject("select slot from address_utxo where tx_hash=?", Long.class, hash))
                .isEqualTo(200L);
        assertThat(sql.queryForObject("select count(*) from address_utxo_unspent where tx_hash=?", Long.class, hash))
                .isZero();
    }

    private static AddressUtxo output(String hash, long slot, int txIndex) {
        return AddressUtxo.builder().txHash(hash).outputIndex(0).slot(slot).blockHash("block" + slot)
                .blockNumber(slot).txIndex(txIndex).ownerAddr("addr_test1" + hash.substring(0, 8))
                .lovelaceAmount(BigInteger.TEN).amounts(List.of()).build();
    }

    @Test
    void anAbortedEarlierPartitionRestoresTheCommittedPendingOutputAndSpend() {
        String pending = "c3".repeat(32);
        String spent = "d4".repeat(32);
        outputs.saveUnspent(List.of(output(spent, 300, 0)));
        commit(300);
        outputs.saveUnspent(List.of(output(pending, 303, 1)));
        TxInput input = TxInput.builder().txHash(spent).outputIndex(0).spentAtSlot(303L)
                .spentAtBlock(303L).spentAtBlockHash("block303").spentTxHash(pending).build();
        outputs.saveSpent(List.of(input));

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            outputs.saveUnspent(List.of(output(pending, 302, 0)));
            outputs.saveUnspent(List.of(output(pending, 301, 0)));
            outputs.saveSpent(List.of(input));
            status.setRollbackOnly();
        });
        assertThat(outputs.findById(pending, 0).orElseThrow().getSlot()).isEqualTo(303);
        commit(303);
        assertThat(sql.queryForObject("select slot from address_utxo_unspent where tx_hash=?", Long.class, pending))
                .isEqualTo(303);
        assertThat(sql.queryForObject("select count(*) from address_utxo_unspent where tx_hash=?", Long.class, spent))
                .isZero();
    }

    private void commit(long slot) {
        outputs.handleCommit(new CommitEvent<>(EventMetadata.builder().slot(slot).block(slot)
                .blockHash("block" + slot).build(), List.of()));
    }
}
