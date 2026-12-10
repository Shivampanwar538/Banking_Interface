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


/** Checks how login records and password changes are stored. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class AppUserRepositoryTest {
    @Autowired AppUserRepository users;

    /** Checks that a manager's role, branch and password flag survive a database round trip. */
    @Test
    void storesAndFindsAUser() {
        users.insert("repo-test-mgr", "hash", "BRANCH_MANAGER", null, 1L, true);

        AppUser user = users.findByUsername("repo-test-mgr").orElseThrow();

        assertEquals("BRANCH_MANAGER", user.role());
        assertEquals(Long.valueOf(1), user.branchId());
        assertNull(user.customerId());
        assertTrue(user.mustChangePassword());
    }

    /** Checks that a missing username returns an empty result. */
    @Test
    void unknownUserIsEmpty() {
        assertTrue(users.findByUsername("nobody-here").isEmpty());
    }

    /** Checks that the database rejects a second login with the same name. */
    @Test
    void usernameMustBeUnique() {
        users.insert("repo-test-dup", "hash", "ADMIN", null, null, true);

        assertThrows(DuplicateKeyException.class,
                () -> users.insert("repo-test-dup", "hash", "ADMIN", null, null, true));
    }

    /** Checks that a customer login needs a linked customer ID. */
    @Test
    void customerWithoutCustomerIdIsRefused() {
        assertThrows(DataAccessException.class,
                () -> users.insert("repo-test-bad", "hash", "CUSTOMER", null, null, true));
    }

    /** Checks that saving the new hash clears the password-change requirement. */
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