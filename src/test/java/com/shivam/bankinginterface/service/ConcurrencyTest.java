package com.shivam.bankinginterface.service;

import com.shivam.bankinginterface.model.TransactionRequest;
import com.shivam.bankinginterface.model.TransactionResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;


/** Checks account balances and outcomes when two requests run at the same time. */
@SpringBootTest
@ActiveProfiles("test")
class ConcurrencyTest {
    private static final String ACCOUNT = "ACC1000011";
    private static final int ROUNDS = 100;

    @Autowired TransactionService service;
    @Autowired JdbcTemplate jdbc;

    /** Restores the starting balances before each concurrency test. */
    @BeforeEach void before() { reset(); }
    /** Clears the test transactions and restores balances after each test. */
    @AfterEach void after() { reset(); }

    /** Removes concurrency test rows and resets the three accounts they use. */
    private void reset() {
        jdbc.update("delete from transaction_audit where transaction_id like 'TXN-C%'");
        jdbc.update("delete from failed_transaction where transaction_id like 'TXN-C%'");
        jdbc.update("delete from bank_transaction where transaction_id like 'TXN-C%'");
        jdbc.update("update account set balance = 10000.00 where account_number = 'ACC1000011'");
        jdbc.update("update account set balance = 1000.00 where account_number = 'ACC1000001'");
        jdbc.update("update account set balance = 1500.00 where account_number = 'ACC1000002'");
    }

    /** Builds a withdrawal against the shared test account. */
    private TransactionRequest withdrawal(String id, String amount) {
        return new TransactionRequest(id, ACCOUNT, null, new BigDecimal(amount), "WITHDRAWAL", "ATM");
    }

    /** Builds an ATM transfer between the two specified accounts. */
    private TransactionRequest transfer(String id, String from, String to, String amount) {
        return new TransactionRequest(id, from, to, new BigDecimal(amount), "TRANSFER", "ATM");
    }

    /** Reads the stored balance for one account number. */
    private BigDecimal balanceOf(String accountNumber) {
        return jdbc.queryForObject("select balance from account where account_number = ?", BigDecimal.class, accountNumber);
    }

    /** Counts rows for one transaction ID in the selected table. */
    private int count(String table, String id) {
        return jdbc.queryForObject("select count(*) from " + table + " where transaction_id = ?", Integer.class, id);
    }

    /** Starts both requests together on separate threads and waits for both outcomes. */
    private List<TransactionResult> race(TransactionRequest x, TransactionRequest y) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CyclicBarrier barrier = new CyclicBarrier(2);
        try {
            Future<TransactionResult> a = pool.submit(() -> { barrier.await(); return service.process(x); });
            Future<TransactionResult> b = pool.submit(() -> { barrier.await(); return service.process(y); });
            return List.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }
    }


    /** Checks that competing withdrawals cannot spend the same balance twice. */
    @Test
    void onlyOneOfTwoCompetingWithdrawalsSucceeds() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            reset();
            String idA = "TXN-C" + round + "-A";
            String idB = "TXN-C" + round + "-B";
            String message = "round " + round;

            List<TransactionResult> results = race(withdrawal(idA, "7000"), withdrawal(idB, "5000"));
            TransactionResult a = results.get(0);
            TransactionResult b = results.get(1);

            if (a.status().equals("SUCCESS")) {
                assertEquals("REJECTED", b.status(), message);
                assertEquals("Insufficient balance", b.reason(), message);
                assertEquals(0, balanceOf(ACCOUNT).compareTo(new BigDecimal("3000.00")), message);
            } else {
                assertEquals("SUCCESS", b.status(), message);
                assertEquals("REJECTED", a.status(), message);
                assertEquals("Insufficient balance", a.reason(), message);
                assertEquals(0, balanceOf(ACCOUNT).compareTo(new BigDecimal("5000.00")), message);
            }
            assertTrue(balanceOf(ACCOUNT).signum() >= 0, message);
            assertEquals(1, count("transaction_audit", idA), message);
            assertEquals(1, count("transaction_audit", idB), message);
        }
    }


    /** Checks that simultaneous copies cause one debit and two audit entries. */
    @Test
    void sameTransactionIdSentTwiceAtOnceChangesBalanceOnce() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            reset();
            String id = "TXN-C" + round + "-D";
            String message = "round " + round;

            TransactionRequest request = withdrawal(id, "1000");
            List<TransactionResult> results = race(request, request);

            long successes = results.stream().filter(r -> r.status().equals("SUCCESS")).count();
            long duplicates = results.stream().filter(r -> r.status().equals("DUPLICATE")).count();
            assertEquals(1, successes, message);
            assertEquals(1, duplicates, message);
            assertEquals(0, balanceOf(ACCOUNT).compareTo(new BigDecimal("9000.00")), message);
            assertEquals(1, count("bank_transaction", id), message);
            assertEquals(2, count("transaction_audit", id), message);
        }
    }

    /** Checks that opposite transfers finish and restore both starting balances. */
    @Test
    void oppositeTransfersAtTheSameTimeBothSucceed() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            reset();
            String message = "round " + round;

            List<TransactionResult> results = race(
                    transfer("TXN-C" + round + "-X", "ACC1000001", "ACC1000002", "100"),
                    transfer("TXN-C" + round + "-Y", "ACC1000002", "ACC1000001", "100"));

            assertEquals("SUCCESS", results.get(0).status(), message);
            assertEquals("SUCCESS", results.get(1).status(), message);
            assertEquals(0, balanceOf("ACC1000001").compareTo(new BigDecimal("1000.00")), message);
            assertEquals(0, balanceOf("ACC1000002").compareTo(new BigDecimal("1500.00")), message);
        }
    }
}