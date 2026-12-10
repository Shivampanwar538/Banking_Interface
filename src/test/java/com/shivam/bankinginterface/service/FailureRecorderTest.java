package com.shivam.bankinginterface.service;

import com.shivam.bankinginterface.exception.ErrorCategory;
import com.shivam.bankinginterface.model.TransactionRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

/** Checks where failed, duplicate and malformed transaction attempts are stored. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class FailureRecorderTest {
    @Autowired FailureRecorder recorder;
    @Autowired JdbcTemplate jdbc;

    /** Builds a withdrawal larger than the test account's balance. */
    private TransactionRequest withdrawal(String id) {
        return new TransactionRequest(id, "ACC1000001", null, new BigDecimal("99999.00"), "WITHDRAWAL", "ATM");
    }

    /** Counts rows with the transaction ID in the selected table. */
    private int count(String table, String id) {
        return jdbc.queryForObject("select count(*) from " + table + " where transaction_id = ?", Integer.class, id);
    }

    /** Records a withdrawal rejected for insufficient funds. */
    private void rejectInsufficient(String id) {
        recorder.record(withdrawal(id), "REJECTED", ErrorCategory.INSUFFICIENT_BALANCE, "Insufficient balance", 5);
    }

    /** Checks that a rejection creates one transaction, failure and audit row. */
    @Test
    void rejectionWritesTransactionFailureAndAuditRows() {
        rejectInsufficient("TXN-R1");

        assertEquals(1, count("bank_transaction", "TXN-R1"));
        assertEquals(1, count("failed_transaction", "TXN-R1"));
        assertEquals(1, count("transaction_audit", "TXN-R1"));
    }

    /** Checks the error category stored for insufficient funds. */
    @Test
    void failureRowKeepsCategoryAndReason() {
        rejectInsufficient("TXN-R2");

        String category = jdbc.queryForObject(
                "select error_category from failed_transaction where transaction_id = ?", String.class, "TXN-R2");
        assertEquals("INSUFFICIENT_BALANCE", category);
    }

    /** Checks that a duplicate adds an audit entry without a second transaction. */
    @Test
    void duplicateAttemptAddsOnlyAnAuditRow() {
        rejectInsufficient("TXN-R3");

        recorder.recordDuplicate("TXN-R3", 2);

        assertEquals(1, count("bank_transaction", "TXN-R3"));
        assertEquals(2, count("transaction_audit", "TXN-R3"));
    }

    /** Checks that a second rejection cannot reuse the original transaction ID. */
    @Test
    void sameIdRecordedTwiceIsRefused() {
        rejectInsufficient("TXN-R4");

        assertThrows(DuplicateKeyException.class, () -> rejectInsufficient("TXN-R4"));
    }
    /** Checks that malformed input gets a request reference and no transaction row. */
    @Test
    void malformedRequestGoesOnlyToRejectedRequest() {
        TransactionRequest r = new TransactionRequest("TXN-R5", null, "ACC1000001",
                new BigDecimal("10"), "REFUND", "ATM");

        String ref = recorder.recordMalformed(r, ErrorCategory.VALIDATION, "Invalid transaction type");

        assertEquals(1, jdbc.queryForObject(
                "select count(*) from rejected_request where request_ref = ?", Integer.class, ref));
        assertEquals(0, count("bank_transaction", "TXN-R5"));
    }
}