package com.shivam.bankinginterface.exception;

/** Signals that an account could not be found. */
public class AccountNotFoundException extends BankException {
    /** Uses the standard missing-account message. */
    public AccountNotFoundException() {
        super(ErrorCategory.ACCOUNT_NOT_FOUND);
    }
}
