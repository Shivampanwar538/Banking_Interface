package com.shivam.bankinginterface.model;

public record RejectedRequest(String requestRef, String transactionId, String type, String channel, String sourceAccount, String destinationAccount, String amount, String errorCategory, String reason) {
}
