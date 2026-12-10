package com.shivam.bankinginterface.model;

/** Links a transaction to its error category and reason. */
public record FailedTransaction(String transactionId, String errorCategory, String reason) {
}
