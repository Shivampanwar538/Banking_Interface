package com.shivam.bankinginterface.exception;

/** Identifies a transaction ID that has already been used. */
public class DuplicateTransactionException extends BankException {
    /** Uses the standard duplicate-transaction message. */
    public DuplicateTransactionException() {
        super(ErrorCategory.DUPLICATE_TRANSACTION);
    }
}
