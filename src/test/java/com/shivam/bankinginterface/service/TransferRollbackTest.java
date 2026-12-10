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


/** Checks that a failed credit also reverses the debit in a transfer. */
@SpringBootTest
@ActiveProfiles("test")
class TransferRollbackTest {
    private static final String MAX_BALANCE = "9999999999999.99";

    @Autowired TransactionService service;
    @Autowired JdbcTemplate jdbc;

    /** Prepares the two transfer accounts before the test. */
    @BeforeEach void before() { reset(); }
    /** Clears the test records and restores both balances afterward. */
    @AfterEach void after() { reset(); }

    /** Removes rollback test rows and restores the two starting balances. */
    private void reset() {
        jdbc.update("delete from transaction_audit where transaction_id like 'TXN-RB%'");
        jdbc.update("delete from failed_transaction where transaction_id like 'TXN-RB%'");
        jdbc.update("delete from bank_transaction where transaction_id like 'TXN-RB%'");
        jdbc.update("update account set balance = 1000.00 where account_number = 'ACC1000001'");
        jdbc.update("update account set balance = 1500.00 where account_number = 'ACC1000002'");
    }

    /** Reads the stored balance for either side of the transfer. */
    private BigDecimal balanceOf(String accountNumber) {
        return jdbc.queryForObject("select balance from account where account_number = ?", BigDecimal.class, accountNumber);
    }

    /** Fills the destination to its limit and checks that the failed transfer preserves both balances. */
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