package com.shivam.bankinginterface.model;

/** Records the outcome, worker thread and time taken for a transaction attempt. */
public record TransactionAudit(String transactionId, String outcome, String threadName, long durationMs) {
}
