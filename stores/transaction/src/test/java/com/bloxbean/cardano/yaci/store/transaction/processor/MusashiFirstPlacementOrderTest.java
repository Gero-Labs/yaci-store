package com.bloxbean.cardano.yaci.store.transaction.processor;

import com.bloxbean.cardano.yaci.store.common.domain.AddressUtxo;
import com.bloxbean.cardano.yaci.store.common.domain.TxInput;
import com.bloxbean.cardano.yaci.store.transaction.domain.Txn;
import com.bloxbean.cardano.yaci.store.transaction.domain.TxnCbor;
import com.bloxbean.cardano.yaci.store.transaction.storage.TransactionCborStorage;
import com.bloxbean.cardano.yaci.store.transaction.storage.TransactionStorage;
import com.bloxbean.cardano.yaci.store.utxo.UtxoStoreConfiguration;
import com.bloxbean.cardano.yaci.store.utxo.storage.UtxoStorage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigInteger;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "spring.application.name=musashi-placement-order-test")
@ActiveProfiles("musashi-postgres-replay")
@Import({MusashiPostgresReplayTest.Database.class, UtxoStoreConfiguration.class})
class MusashiFirstPlacementOrderTest {
    private static final String TX = "ac".repeat(32);
    private static final String INPUT = "ed".repeat(32);
    private static final String FIRST = "01".repeat(32);
    private static final String SECOND = "02".repeat(32);

    @Autowired private TransactionStorage transactions;
    @Autowired private TransactionCborStorage cbors;
    @Autowired private UtxoStorage outputs;
    @Autowired private JdbcTemplate sql;

    @Test
    void aLaterPartitionCanWriteFirstAndCannotReplaceTheEarlierPlacementOnRetry() {
        // Model two parallel partitions committing in reverse chain order, then retry the later one.
        write(101L, SECOND, 0, (byte) 2);
        assertThat(outputs.findById(TX, 0).orElseThrow().getBlockHash()).isEqualTo(SECOND);
        write(100L, FIRST, 236, (byte) 1);
        write(101L, SECOND, 0, (byte) 2);
        assertThat(outputs.findById(TX, 0).orElseThrow().getBlockHash()).isEqualTo(FIRST);

        transactions.deleteBySlotGreaterThan(100L);
        cbors.deleteBySlotGreaterThan(100L);
        outputs.deleteUnspentBySlotGreaterThan(100L);
        outputs.deleteSpentBySlotGreaterThan(100L);

        assertThat(sql.queryForObject("select block_hash from transaction where tx_hash=? and tx_index=236", String.class, TX))
                .isEqualTo(FIRST);
        assertThat(sql.queryForObject("select cbor_data from transaction_cbor where tx_hash=? and slot=100", byte[].class, TX))
                .containsExactly((byte) 1);
        assertThat(sql.queryForObject("select block_hash from address_utxo where tx_hash=? and output_index=0", String.class, TX))
                .isEqualTo(FIRST);
        assertThat(sql.queryForObject("select spent_at_block_hash from tx_input where tx_hash=? and output_index=0", String.class, INPUT))
                .isEqualTo(FIRST);
    }

    private void write(long slot, String blockHash, int index, byte witness) {
        transactions.saveAll(List.of(Txn.builder().txHash(TX).slot(slot).blockHash(blockHash)
                .blockNumber(slot).txIndex(index).fee(BigInteger.ONE).build()));
        cbors.save(List.of(TxnCbor.builder().txHash(TX).slot(slot).cborSize(1).cborData(new byte[]{witness}).build()));
        outputs.saveUnspent(List.of(AddressUtxo.builder().txHash(TX).outputIndex(0).txIndex(index)
                .slot(slot).blockHash(blockHash).blockNumber(slot).lovelaceAmount(BigInteger.TEN)
                .ownerAddr("addr_test1qz6yg3ljtavm7gegp55lm65h7n35rc9u682q0n5q4rc3ahs7eqynq9vqsn44cu6lmxlmrmznhz6sq8zt88fjcyttfyssvvdmgu")
                .amounts(List.of()).build()));
        outputs.saveSpent(List.of(TxInput.builder().txHash(INPUT).outputIndex(0).spentTxHash(TX)
                .spentAtSlot(slot).spentAtBlock(slot).spentAtBlockHash(blockHash).build()));
    }
}
