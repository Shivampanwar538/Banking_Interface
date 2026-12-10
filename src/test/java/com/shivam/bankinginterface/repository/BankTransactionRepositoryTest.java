package com.shivam.bankinginterface.repository;

import com.shivam.bankinginterface.model.BankTransaction;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

/** Checks transaction ID lookups and uniqueness in the database. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class BankTransactionRepositoryTest {

    @Autowired
    BankTransactionRepository transactionRepository;

    /** Builds a successful deposit with the supplied ID. */
    private BankTransaction deposit(String id) {
        return new BankTransaction(id, "DEPOSIT", "ATM", null, "ACC1000001",
                new BigDecimal("100.00"), "SUCCESS");
    }

    /** Checks that a newly saved transaction can be found by ID. */
    @Test
    void insertedTransactionExists() {
        transactionRepository.insert(deposit("TXN-T1"));

        assertTrue(transactionRepository.existsByTransactionId("TXN-T1"));
    }

    /** Checks that a missing transaction ID returns false. */
    @Test
    void unknownTransactionDoesNotExist() {
        assertFalse(transactionRepository.existsByTransactionId("NOPE"));
    }

    /** Checks that the database rejects a second transaction with the same ID. */
    @Test
    void duplicateTransactionIdIsRefused() {
        transactionRepository.insert(deposit("TXN-T2"));

        assertThrows(DuplicateKeyException.class, () -> transactionRepository.insert(deposit("TXN-T2")));
    }
}
