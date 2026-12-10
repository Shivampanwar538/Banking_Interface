package com.shivam.bankinginterface.model;

/** Returns the outcome of a transaction and the reason shown to the caller. */
public record TransactionResult(String transactionId, String status, String reason) {}
