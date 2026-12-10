package com.shivam.bankinginterface.security;

import com.shivam.bankinginterface.exception.BadRequestException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;


/** Checks replacement password rules and generated temporary passwords. */
class PasswordToolsTest {
    /** Accepts a replacement that meets the length and character rules. */
    @Test void acceptsAStrongPassword() {
        assertDoesNotThrow(() -> PasswordRules.validate("Better@6789", "Old@12345"));
    }

    /** Rejects a replacement shorter than the minimum length. */
    @Test void rejectsAShortPassword() {
        assertThrows(BadRequestException.class, () -> PasswordRules.validate("a1", "x"));
    }
    /** Rejects a replacement made entirely of letters. */
    @Test void rejectsAPasswordWithoutADigit() {
        assertThrows(BadRequestException.class, () -> PasswordRules.validate("onlyletters", "x"));
    }
    /** Rejects reuse of the current password. */
    @Test void rejectsTheSamePassword() {
        assertThrows(BadRequestException.class, () -> PasswordRules.validate("Same@12345", "Same@12345"));
    }
    /** Rejects a replacement over the configured length limit. */
    @Test void rejectsAPasswordLongerThanBcryptAllows() {
        assertThrows(BadRequestException.class, () -> PasswordRules.validate("a1" + "x".repeat(80), "x"));
    }

    /** Checks the generated length, allowed characters and variation between calls. */
    @Test void temporaryPasswordLooksRight() {
        String password = TemporaryPassword.generate();

        assertEquals(10, password.length());
        assertTrue(password.chars().allMatch(c -> TemporaryPassword.ALPHABET.indexOf(c) >= 0));
        assertNotEquals(password, TemporaryPassword.generate());
    }
}