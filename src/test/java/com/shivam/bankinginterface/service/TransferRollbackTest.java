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

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * WHAT WE TEST: a failure after the debit undoes the debit and is recorded as FAILED.
 * WITH WHAT: a destination balance set to the DECIMAL(15,2) maximum, so the credit fails in MySQL;
 *            balances are re-read through separate connections after the service returns.
 */
@SpringBootTest
@ActiveProfiles("test")
class TransferRollbackTest {
    private static final String MAX_BALANCE = "9999999999999.99";   // the largest value DECIMAL(15,2) can hold

    @Autowired TransactionService service;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach void before() { reset(); }
    @AfterEach void after() { reset(); }

    private void reset() {
        jdbc.update("delete from transaction_audit where transaction_id like 'TXN-RB%'");
        jdbc.update("delete from failed_transaction where transaction_id like 'TXN-RB%'");
        jdbc.update("delete from bank_transaction where transaction_id like 'TXN-RB%'");
        jdbc.update("update account set balance = 1000.00 where account_number = 'ACC1000001'");
        jdbc.update("update account set balance = 1500.00 where account_number = 'ACC1000002'");
    }

    private BigDecimal balanceOf(String accountNumber) {
        return jdbc.queryForObject("select balance from account where account_number = ?", BigDecimal.class, accountNumber);
    }

    @Test
    void failureAfterTheDebitUndoesTheDebitAndIsRecorded() {
        jdbc.update("update account set balance = ? where account_number = 'ACC1000002'", new BigDecimal(MAX_BALANCE));

        TransactionResult result = service.process(new TransactionRequest(
                "TXN-RB1", "ACC1000001", "ACC1000002", new BigDecimal("10"), "TRANSFER", "ATM"));

        assertEquals("FAILED", result.status());
        assertEquals("System error", result.reason());

        assertEquals(0, balanceOf("ACC1000001").compareTo(new BigDecimal("1000.00")));
        assertEquals(0, balanceOf("ACC1000002").compareTo(new BigDecimal(MAX_BALANCE)));

        assertEquals("FAILED", jdbc.queryForObject(
                "select status from bank_transaction where transaction_id = 'TXN-RB1'", String.class));
        assertEquals("SYSTEM_ERROR", jdbc.queryForObject(
                "select error_category from failed_transaction where transaction_id = 'TXN-RB1'", String.class));
        assertEquals("FAILED", jdbc.queryForObject(
                "select outcome from transaction_audit where transaction_id = 'TXN-RB1'", String.class));
    }
}