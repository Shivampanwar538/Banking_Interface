package com.shivam.bankinginterface.exception;

/** Signals that a transaction needs an active account. */
public class AccountNotActiveException extends BankException {
    /** Records why the account cannot be used. */
    public AccountNotActiveException(String message){
        super(ErrorCategory.ACCOUNT_NOT_ACTIVE, message);
    }
}
