package com.shivam.bankinginterface.model;

import java.math.BigDecimal;

/** Holds the operation, accounts, amount and channel submitted for processing. */
public record TransactionRequest(String transactionId, String sourceAccount, String destinationAccount, BigDecimal amount, String type, String channel) {}
