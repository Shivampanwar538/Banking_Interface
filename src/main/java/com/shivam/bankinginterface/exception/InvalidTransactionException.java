package com.shivam.bankinginterface.exception;

/** Signals that a request broke a transaction rule. */
public class InvalidTransactionException extends BankException {
    /** Records the validation rule that the request broke. */
    public InvalidTransactionException(String message) {
        super(ErrorCategory.VALIDATION, message);
    }
}
