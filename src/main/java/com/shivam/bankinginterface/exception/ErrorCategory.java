package com.shivam.bankinginterface.exception;

/** Lists the reasons a transaction can fail or be rejected. */
public enum ErrorCategory {
    VALIDATION ("Invalid Transaction"),
    ACCOUNT_NOT_FOUND("Account not found"),
    ACCOUNT_NOT_ACTIVE("Account not active"),
    INSUFFICIENT_BALANCE("Insufficient balance"),
    DUPLICATE_TRANSACTION("Duplicate transaction"),
    SYSTEM_ERROR("System error");

    private final String defaultMessage;

    /** Assigns a default message to the category. */
    ErrorCategory(String defaultMessage) {
        this.defaultMessage = defaultMessage;
    }
    /** Returns the message used when no specific reason is supplied. */
    public String getDefaultMessage() {
        return defaultMessage;
    }
}
