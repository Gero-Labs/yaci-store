package com.bloxbean.cardano.yaci.store.transaction.storage.impl;

import com.bloxbean.cardano.yaci.store.transaction.domain.Txn;
import com.bloxbean.cardano.yaci.store.transaction.domain.TxnCbor;
import com.bloxbean.cardano.yaci.store.transaction.storage.TransactionCborStorage;
import com.bloxbean.cardano.yaci.store.transaction.storage.TransactionStorage;
import com.bloxbean.cardano.yaci.store.transaction.storage.impl.model.TxnCborEntity;
import com.bloxbean.cardano.yaci.store.transaction.storage.impl.repository.TxnCborRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigInteger;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:repeat_transactions")
class RepeatedTransactionPlacementIT {
    private static final String TX = "ab".repeat(32);
    @Autowired TransactionStorage transactions;
    @Autowired TransactionCborStorage cbors;
    @Autowired JdbcTemplate sql;
    @Autowired TxnCborRepository cborRows;

    @Test
    void rollbackKeepsTheFirstBlockAndItsSignedBytesWhenPartitionsArriveOutOfOrder() {
        write(101, 0, (byte) 2);
        write(100, 236, (byte) 1);
        write(101, 0, (byte) 2);

        transactions.deleteBySlotGreaterThan(100L);
        cbors.deleteBySlotGreaterThan(100L);

        assertThat(sql.queryForObject("select tx_index from transaction where tx_hash=? and slot=100 and block_hash=?",
                Integer.class, TX, "block100")).isEqualTo(236);
        assertThat(sql.queryForObject("select cbor_data from transaction_cbor where tx_hash=? and slot=100",
                byte[].class, TX)).containsExactly((byte) 1);
    }

    @Test
    @Transactional
    void oneBatchAndASecondCallInTheSameTransactionKeepTheEarliestPayload() {
        String hash = "de".repeat(32);
        Txn later = Txn.builder().txHash(hash).slot(301L).blockNumber(301L).txIndex(0)
                .blockHash("later").fee(BigInteger.TWO).build();
        Txn earlier = Txn.builder().txHash(hash).slot(300L).blockNumber(300L).txIndex(236)
                .blockHash("earlier").fee(BigInteger.ONE).build();

        transactions.saveAll(List.of(later, earlier, later));
        transactions.saveAll(List.of(later));

        assertThat(sql.queryForObject("select count(*) from transaction where tx_hash = ? and slot = 300 " +
                "and block_hash = 'earlier' and tx_index = 236 and fee = 1", Long.class, hash)).isOne();
    }

    @Test
    @Transactional
    void aQueuedSignedEnvelopeSurvivesALaterInclusionInTheSameTransaction() {
        String hash = "fa".repeat(32);
        cborRows.save(TxnCborEntity.builder().txHash(hash).slot(400L).cborSize(1)
                .cborData(new byte[]{1}).build());

        cbors.save(List.of(TxnCbor.builder().txHash(hash).slot(401L).cborSize(1)
                .cborData(new byte[]{2}).build()));

        assertThat(sql.queryForObject("select cbor_data from transaction_cbor where tx_hash = ? and slot = 400",
                byte[].class, hash)).containsExactly((byte) 1);
    }

    private void write(long slot, int txIndex, byte witness) {
        transactions.saveAll(List.of(Txn.builder().txHash(TX).slot(slot).blockNumber(slot).blockHash("block" + slot)
                .txIndex(txIndex).build()));
        cbors.save(List.of(TxnCbor.builder().txHash(TX).slot(slot).cborData(new byte[]{witness}).cborSize(1).build()));
    }
}
