package com.shivam.bankinginterface.model;

import java.math.BigDecimal;

/** Holds a transaction's account numbers, amount and recorded outcome. */
public record BankTransaction(String transactionId, String type, String channel, String sourceAccount, String destinationAccount ,BigDecimal amount, String status) {}
