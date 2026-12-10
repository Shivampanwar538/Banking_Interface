package com.shivam.bankinginterface.model;

/** Keeps rejected input under a separate reference, even when its transaction ID is missing. */
public record RejectedRequest(String requestRef, String transactionId, String type, String channel, String sourceAccount, String destinationAccount, String amount, String errorCategory, String reason) {
}
