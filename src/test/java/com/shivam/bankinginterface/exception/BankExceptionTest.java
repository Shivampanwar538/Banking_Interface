package com.shivam.bankinginterface.exception;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Checks the category and message attached to banking errors. */
class BankExceptionTest {
    /** Checks the default error for a missing account. */
    @Test void accountNotFound() { check(new AccountNotFoundException(), ErrorCategory.ACCOUNT_NOT_FOUND, "Account not found"); }
    /** Checks the default error for a withdrawal the account cannot cover. */
    @Test void insufficientBalance() { check(new InsufficientBalanceException(), ErrorCategory.INSUFFICIENT_BALANCE, "Insufficient balance"); }
    /** Checks the default error for a repeated transaction ID. */
    @Test void duplicate() { check(new DuplicateTransactionException(), ErrorCategory.DUPLICATE_TRANSACTION, "Duplicate transaction"); }
    /** Checks that a validation error keeps its specific reason. */
    @Test void invalid() { check(new InvalidTransactionException("Invalid amount"), ErrorCategory.VALIDATION, "Invalid amount"); }
    /** Checks that an inactive-account error keeps the account's status in its message. */
    @Test void notActive() { check(new AccountNotActiveException("Account is frozen"), ErrorCategory.ACCOUNT_NOT_ACTIVE, "Account is frozen"); }

    /** Compares the error's category and message with the expected values. */
    private void check(BankException e, ErrorCategory category, String message) {
        assertEquals(category, e.getCategory());
        assertEquals(message, e.getMessage());
    }
}