package com.shivam.bankinginterface.model;

import java.math.BigDecimal;

/** Holds an account's owner, branch, number, balance and status. */
public record Account(long accountId, long customerId, long branchId, String accountNumber, BigDecimal balance, String status) {

}
