package com.shivam.bankinginterface.security;

import com.shivam.bankinginterface.exception.BadRequestException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * WHAT WE TEST: the new-password rules and the temporary password generator.
 * WITH WHAT: plain JUnit on the two helper classes; no Spring, no database.
 */
class PasswordToolsTest {
    @Test void acceptsAStrongPassword() {
        assertDoesNotThrow(() -> PasswordRules.validate("Better@6789", "Old@12345"));
    }

    @Test void rejectsAShortPassword() {
        assertThrows(BadRequestException.class, () -> PasswordRules.validate("a1", "x"));
    }
    @Test void rejectsAPasswordWithoutADigit() {
        assertThrows(BadRequestException.class, () -> PasswordRules.validate("onlyletters", "x"));
    }
    @Test void rejectsTheSamePassword() {
        assertThrows(BadRequestException.class, () -> PasswordRules.validate("Same@12345", "Same@12345"));
    }
    @Test void rejectsAPasswordLongerThanBcryptAllows() {
        assertThrows(BadRequestException.class, () -> PasswordRules.validate("a1" + "x".repeat(80), "x"));
    }

    @Test void temporaryPasswordLooksRight() {
        String password = TemporaryPassword.generate();

        assertEquals(10, password.length());
        assertTrue(password.chars().allMatch(c -> TemporaryPassword.ALPHABET.indexOf(c) >= 0));
        assertNotEquals(password, TemporaryPassword.generate());
    }
}