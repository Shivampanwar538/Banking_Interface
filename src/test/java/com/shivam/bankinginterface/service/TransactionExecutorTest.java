package com.shivam.bankinginterface.service;

import com.shivam.bankinginterface.exception.*;
import com.shivam.bankinginterface.model.TransactionRequest;
import com.shivam.bankinginterface.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

/** Checks balance changes and account rules against the database. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class TransactionExecutorTest {
    @Autowired TransactionExecutor executor;
    @Autowired AccountRepository accounts;
    @Autowired BankTransactionRepository transactions;

    /** Builds an ATM request with the specified accounts and amount. */
    private TransactionRequest req(String id, String type, String src, String dst, String amount) {
        return new TransactionRequest(id, src, dst, new BigDecimal(amount), type, "ATM");
    }

    /** Reads the account's balance after an operation. */
    private BigDecimal balanceOf(String number) {
        return accounts.findByAccountNumber(number).orElseThrow().balance();
    }

    /** Checks that a deposit credits the account and saves the transaction ID. */
    @Test
    void depositAddsMoneyAndRecordsTransaction() {
        executor.execute(req("TXN-E1", "DEPOSIT", null, "ACC1000001", "500"));

        assertEquals(0, balanceOf("ACC1000001").compareTo(new BigDecimal("1500.00")));
        assertTrue(transactions.existsByTransactionId("TXN-E1"));
    }

    /** Checks the balance after withdrawing from an active account. */
    @Test
    void withdrawalSubtractsMoney() {
        executor.execute(req("TXN-E2", "WITHDRAWAL", "ACC1000001", null, "400"));

        assertEquals(0, balanceOf("ACC1000001").compareTo(new BigDecimal("600.00")));
    }

    /** Expects an insufficient-balance error when a withdrawal exceeds the balance. */
    @Test
    void withdrawalBeyondBalanceIsRejected() {
        assertThrows(InsufficientBalanceException.class,
                () -> executor.execute(req("TXN-E3", "WITHDRAWAL", "ACC1000001", null, "1000.01")));
    }

    /** Checks that a deposit needs an existing destination account. */
    @Test
    void unknownAccountIsRejected() {
        assertThrows(AccountNotFoundException.class,
                () -> executor.execute(req("TXN-E4", "DEPOSIT", null, "NOPE", "10")));
    }

    /** Checks that the rejection message identifies the frozen account status. */
    @Test
    void frozenAccountIsRejected() {
        AccountNotActiveException e = assertThrows(AccountNotActiveException.class,
                () -> executor.execute(req("TXN-E5", "DEPOSIT", null, "ACC3000002", "10")));

        assertEquals("Account is frozen", e.getMessage());
    }
    /** Checks the debit and credit balances after a transfer. */
    @Test
    void transferMovesMoneyBetweenAccounts() {
        executor.execute(req("TXN-E6", "TRANSFER", "ACC1000001", "ACC1000002", "300"));

        assertEquals(0, balanceOf("ACC1000001").compareTo(new BigDecimal("700.00")));
        assertEquals(0, balanceOf("ACC1000002").compareTo(new BigDecimal("1800.00")));
    }

    /** Checks that insufficient funds leave both transfer balances intact. */
    @Test
    void transferBeyondBalanceIsRejectedAndChangesNothing() {
        assertThrows(InsufficientBalanceException.class,
                () -> executor.execute(req("TXN-E7", "TRANSFER", "ACC1000001", "ACC1000002", "1000.01")));

        assertEquals(0, balanceOf("ACC1000001").compareTo(new BigDecimal("1000.00")));
        assertEquals(0, balanceOf("ACC1000002").compareTo(new BigDecimal("1500.00")));
    }

    /** Checks that a frozen destination prevents a debit from the source. */
    @Test
    void transferToFrozenAccountIsRejected() {
        assertThrows(AccountNotActiveException.class,
                () -> executor.execute(req("TXN-E8", "TRANSFER", "ACC1000001", "ACC3000002", "10")));

        assertEquals(0, balanceOf("ACC1000001").compareTo(new BigDecimal("1000.00")));
    }

    /** Checks that a transfer needs an existing source account. */
    @Test
    void transferFromUnknownAccountIsRejected() {
        assertThrows(AccountNotFoundException.class,
                () -> executor.execute(req("TXN-E9", "TRANSFER", "NOPE", "ACC1000002", "10")));
    }
}