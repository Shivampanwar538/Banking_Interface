package com.shivam.bankinginterface.exception;

/** Signals that the source account cannot cover the amount. */
public class InsufficientBalanceException extends BankException {
    /** Uses the standard insufficient-balance message. */
    public InsufficientBalanceException() {
        super(ErrorCategory.INSUFFICIENT_BALANCE);
    }
}
