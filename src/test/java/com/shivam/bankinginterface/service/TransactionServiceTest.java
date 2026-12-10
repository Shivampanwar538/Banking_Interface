package com.shivam.bankinginterface.service;

import com.shivam.bankinginterface.model.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Checks transaction outcomes, balances and records through the service. */
@SpringBootTest
@ActiveProfiles("test")
class TransactionServiceTest {
    @Autowired TransactionService service;
    @Autowired JdbcTemplate jdbc;

    /** Removes test transaction rows, clears rejected requests and restores the test balance. */
    @AfterEach
    void cleanup() {
        jdbc.update("delete from transaction_audit where transaction_id like 'TXN-S%'");
        jdbc.update("delete from failed_transaction where transaction_id like 'TXN-S%'");
        jdbc.update("delete from bank_transaction where transaction_id like 'TXN-S%'");
        jdbc.update("update account set balance = 1000.00 where account_number = 'ACC1000001'");
        jdbc.update("delete from rejected_request");
    }

    /** Builds an ATM deposit for the given account and amount. */
    private TransactionRequest deposit(String id, String account, String amount) {
        return new TransactionRequest(id, null, account, new BigDecimal(amount), "DEPOSIT", "ATM");
    }

    /** Counts rows for a transaction ID in the selected table. */
    private int count(String table, String id) {
        return jdbc.queryForObject("select count(*) from " + table + " where transaction_id = ?", Integer.class, id);
    }

    /** Reads the balance of the account used by the deposit tests. */
    private BigDecimal balance() {
        return jdbc.queryForObject("select balance from account where account_number = 'ACC1000001'", BigDecimal.class);
    }
    /** Counts rejected requests matching the test condition. */
    private int rejectedCount(String where) {
        return jdbc.queryForObject("select count(*) from rejected_request where " + where, Integer.class);
    }

    /** Checks that a deposit credits the account and writes transaction and audit rows. */
    @Test
    void successfulDepositStoresAllRows() {
        TransactionResult result = service.process(deposit("TXN-S1", "ACC1000001", "100"));

        assertEquals("SUCCESS", result.status());
        assertEquals(0, balance().compareTo(new BigDecimal("1100.00")));
        assertEquals(1, count("bank_transaction", "TXN-S1"));
        assertEquals(1, count("transaction_audit", "TXN-S1"));
        assertEquals(0, count("failed_transaction", "TXN-S1"));
    }

    /** Checks that an unaffordable withdrawal records a failure and preserves the balance. */
    @Test
    void insufficientBalanceIsRejectedAndRecorded() {
        TransactionRequest r = new TransactionRequest("TXN-S2", "ACC1000001", null,
                new BigDecimal("99999"), "WITHDRAWAL", "ATM");

        TransactionResult result = service.process(r);

        assertEquals("REJECTED", result.status());
        assertEquals("Insufficient balance", result.reason());
        assertEquals(0, balance().compareTo(new BigDecimal("1000.00")));
        assertEquals(1, count("failed_transaction", "TXN-S2"));
    }

    /** Checks that a deposit to a frozen account returns the specific rejection reason. */
    @Test
    void frozenAccountIsRejectedWithReason() {
        TransactionResult result = service.process(deposit("TXN-S3", "ACC3000002", "10"));

        assertEquals("REJECTED", result.status());
        assertEquals("Account is frozen", result.reason());
    }

    /** Checks that a negative deposit is rejected and a transaction row is stored. */
    @Test
    void negativeAmountIsRejectedAndStored() {
        TransactionResult result = service.process(deposit("TXN-S4", "ACC1000001", "-5"));

        assertEquals("REJECTED", result.status());
        assertEquals("Invalid amount", result.reason());
        assertEquals(1, count("bank_transaction", "TXN-S4"));
    }

    /** Checks that a repeated deposit adds an audit entry and credits the account once. */
    @Test
    void duplicateDoesNotChangeTheBalanceTwice() {
        service.process(deposit("TXN-S5", "ACC1000001", "100"));

        TransactionResult second = service.process(deposit("TXN-S5", "ACC1000001", "100"));

        assertEquals("DUPLICATE", second.status());
        assertEquals(0, balance().compareTo(new BigDecimal("1100.00")));
        assertEquals(1, count("bank_transaction", "TXN-S5"));
        assertEquals(2, count("transaction_audit", "TXN-S5"));
    }


    /** Checks that a deposit submitted without a channel is stored as INTERNET. */
    @Test
    void missingChannelDefaultsToInternet() {
        TransactionRequest r = new TransactionRequest("TXN-S7", null, "ACC1000001",
                new BigDecimal("10"), "DEPOSIT", null);

        TransactionResult result = service.process(r);

        assertEquals("SUCCESS", result.status());
        String channel = jdbc.queryForObject(
                "select channel from bank_transaction where transaction_id = ?", String.class, "TXN-S7");
        assertEquals("INTERNET", channel);
    }

    /** Checks that an unsupported type is kept in the rejected requests table. */
    @Test
    void unknownTypeIsRejectedAndKeptAsRejectedRequest() {
        TransactionRequest r = new TransactionRequest("TXN-S6", null, "ACC1000001",
                new BigDecimal("10"), "REFUND", "ATM");

        TransactionResult result = service.process(r);

        assertEquals("REJECTED", result.status());
        assertEquals("Invalid transaction type", result.reason());
        assertEquals(0, count("bank_transaction", "TXN-S6"));
        assertEquals(1, rejectedCount("transaction_id = 'TXN-S6'"));
    }
    /** Checks that a request can be recorded even when its transaction ID is missing. */
    @Test
    void missingTransactionIdIsKeptAsRejectedRequest() {
        TransactionRequest r = new TransactionRequest(null, null, "ACC1000001",
                new BigDecimal("10"), "DEPOSIT", "ATM");

        TransactionResult result = service.process(r);

        assertEquals("REJECTED", result.status());
        assertEquals("Missing transaction id", result.reason());
        assertEquals(1, rejectedCount("transaction_id is null"));
    }

    /** Checks that a missing amount produces a stored rejection. */
    @Test
    void nullAmountIsRejectedAndKept() {
        TransactionRequest r = new TransactionRequest("TXN-S8", null, "ACC1000001", null, "DEPOSIT", "ATM");

        TransactionResult result = service.process(r);

        assertEquals("REJECTED", result.status());
        assertEquals("Invalid amount", result.reason());
        assertEquals(1, rejectedCount("transaction_id = 'TXN-S8'"));
    }

    /** Checks that an unsupported channel produces a stored rejection. */
    @Test
    void invalidChannelIsRejectedAndKept() {
        TransactionRequest r = new TransactionRequest("TXN-S9", null, "ACC1000001",
                new BigDecimal("10"), "DEPOSIT", "FAX");

        TransactionResult result = service.process(r);

        assertEquals("REJECTED", result.status());
        assertEquals("Invalid channel", result.reason());
        assertEquals(1, rejectedCount("transaction_id = 'TXN-S9'"));
    }
}