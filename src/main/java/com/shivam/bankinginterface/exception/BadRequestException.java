package com.shivam.bankinginterface.exception;

/** Signals invalid input to an API endpoint. */
public class BadRequestException extends RuntimeException {
    /** Stores the message explaining which input is invalid. */
    public BadRequestException(String message) {
        super(message);
    }
}