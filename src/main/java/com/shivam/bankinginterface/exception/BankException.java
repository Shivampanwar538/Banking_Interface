package com.shivam.bankinginterface.exception;

/** Groups transaction errors by the reason processing stopped. */
public abstract class BankException extends RuntimeException {
    private final ErrorCategory category;

    /** Uses the category's default message. */
    protected BankException(ErrorCategory category) {
        this(category, category.getDefaultMessage());
    }

    /** Stores the error category with a more specific message. */
    protected BankException(ErrorCategory category, String message) {
        super(message);
        this.category = category;
    }
    /** Returns the category used in failure records. */
    public ErrorCategory getCategory() { return category; }
}
