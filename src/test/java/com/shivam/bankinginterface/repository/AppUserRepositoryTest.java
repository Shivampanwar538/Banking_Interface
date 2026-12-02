package com.shivam.bankinginterface.repository;

import com.shivam.bankinginterface.model.AppUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * WHAT WE TEST: users are stored and read back correctly, and the table's constraints hold.
 * WITH WHAT: the real MySQL test schema; each test is rolled back by @Transactional.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class AppUserRepositoryTest {
    @Autowired AppUserRepository users;

    @Test
    void storesAndFindsAUser() {
        users.insert("repo-test-mgr", "hash", "BRANCH_MANAGER", null, 1L, true);

        AppUser user = users.findByUsername("repo-test-mgr").orElseThrow();

        assertEquals("BRANCH_MANAGER", user.role());
        assertEquals(Long.valueOf(1), user.branchId());
        assertNull(user.customerId());
        assertTrue(user.mustChangePassword());
    }

    @Test
    void unknownUserIsEmpty() {
        assertTrue(users.findByUsername("nobody-here").isEmpty());
    }

    @Test
    void usernameMustBeUnique() {
        users.insert("repo-test-dup", "hash", "ADMIN", null, null, true);

        assertThrows(DuplicateKeyException.class,
                () -> users.insert("repo-test-dup", "hash", "ADMIN", null, null, true));
    }

    @Test
    void customerWithoutCustomerIdIsRefused() {
        assertThrows(DataAccessException.class,
                () -> users.insert("repo-test-bad", "hash", "CUSTOMER", null, null, true));
    }

    @Test
    void updatePasswordClearsTheFlag() {
        users.insert("repo-test-pw", "old", "ADMIN", null, null, true);
        AppUser before = users.findByUsername("repo-test-pw").orElseThrow();

        users.updatePassword(before.userId(), "new");

        AppUser after = users.findByUsername("repo-test-pw").orElseThrow();
        assertEquals("new", after.passwordHash());
        assertFalse(after.mustChangePassword());
    }
}