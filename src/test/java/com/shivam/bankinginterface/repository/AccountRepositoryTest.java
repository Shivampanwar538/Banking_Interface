package com.shivam.bankinginterface.repository;

import com.shivam.bankinginterface.model.Account;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/** Checks database lookups, balance updates and account locks. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class AccountRepositoryTest {
    @Autowired AccountRepository accountRepository;

    /** Checks that lookup by account number returns the expected balance. */
    @Test
    void findsExistingAccount() {
        Optional<Account> result = accountRepository.findByAccountNumber("ACC1000011");

        assertTrue(result.isPresent());
        assertEquals(0, result.get().balance().compareTo(new BigDecimal("10000.00")));
    }
    /** Checks that an unknown account number yields an empty result. */
    @Test
    void returnsEmptyForUnknownAccount() {
        Optional<Account> result = accountRepository.findByAccountNumber("Ac1");

        assertTrue(result.isEmpty());
    }
    /** Checks that a credit updates one row and increases its balance. */
    @Test

    void addsToBalance() {
        int rows = accountRepository.addToBalance(1L, new BigDecimal("500"));

        assertEquals(1, rows);
        Account updated = accountRepository.findByAccountNumber("ACC1000001").get();
        assertEquals(0, updated.balance().compareTo(new BigDecimal("1500.00")));
    }
    /** Expects zero updated rows for a missing account ID. */
    @Test
    void unknownAccountChangesNothing() {
        int rows = accountRepository.addToBalance(999L, new BigDecimal("10"));

        assertEquals(0, rows);
    }
    /** Checks that the database prevents a negative balance. */
    @Test
    void overdraftIsRefused() {
        UncategorizedSQLException e = assertThrows(UncategorizedSQLException.class,
                () -> accountRepository.addToBalance(1L, new BigDecimal("-5000")));

        assertEquals(3819, e.getSQLException().getErrorCode());
    }
    /** Checks that a locking lookup returns the expected account. */
    @Test
    void locksAndReturnsExistingAccount() {
        Optional<Account> result = accountRepository.findByIdForUpdate(11L);
        assertTrue(result.isPresent());
        assertEquals("ACC1000011", result.get().accountNumber());
    }

    /** Checks that a locking lookup returns no row for a missing ID. */
    @Test
    void lockOnUnknownIdReturnsEmpty() {
        assertTrue(accountRepository.findByIdForUpdate(999L).isEmpty());
    }
}
