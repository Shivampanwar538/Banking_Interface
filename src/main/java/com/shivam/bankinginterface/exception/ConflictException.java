package com.shivam.bankinginterface.exception;

/** Signals that the requested change conflicts with existing data. */
public class ConflictException extends RuntimeException {
    /** Stores the reason the change cannot be applied. */
    public ConflictException(String message) {
        super(message);
    }
}