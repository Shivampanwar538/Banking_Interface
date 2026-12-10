package com.shivam.bankinginterface.service;

import com.shivam.bankinginterface.exception.InvalidTransactionException;
import com.shivam.bankinginterface.model.TransactionRequest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

/** Checks the input rules for deposits, withdrawals and transfers. */
class TransactionValidatorTest {
    private final TransactionValidator validator = new TransactionValidator();

    /** Builds an ATM request and allows the test to omit the amount. */
    private TransactionRequest request(String type, String src, String dst, String amount) {
        BigDecimal value = amount == null ? null : new BigDecimal(amount);
        return new TransactionRequest("TXN1", src, dst, value, type, "ATM");
    }

    /** Checks that validation fails with the expected message. */
    private void assertRejected(TransactionRequest r, String message) {
        InvalidTransactionException e = assertThrows(InvalidTransactionException.class, () -> validator.validate(r));
        assertEquals(message, e.getMessage());
    }

    /** Accepts a deposit with a destination account and no source. */
    @Test void validDepositPasses() { assertDoesNotThrow(() -> validator.validate(request("DEPOSIT", null, "ACC1", "100.00"))); }
    /** Accepts a withdrawal with a source account and no destination. */
    @Test void validWithdrawalPasses() { assertDoesNotThrow(() -> validator.validate(request("WITHDRAWAL", "ACC1", null, "100"))); }
    /** Accepts a transfer between two different accounts. */
    @Test void validTransferPasses() { assertDoesNotThrow(() -> validator.validate(request("TRANSFER", "ACC1", "ACC2", "100.50"))); }

    /** Rejects an unsupported operation such as a refund. */
    @Test void unknownTypeRejected() { assertRejected(request("REFUND", null, "ACC1", "10"), "Invalid transaction type"); }
    /** Rejects a deposit of zero. */
    @Test void zeroAmountRejected() { assertRejected(request("DEPOSIT", null, "ACC1", "0"), "Invalid amount"); }
    /** Rejects a deposit below zero. */
    @Test void negativeAmountRejected() { assertRejected(request("DEPOSIT", null, "ACC1", "-5"), "Invalid amount"); }
    /** Rejects a request with no amount. */
    @Test void missingAmountRejected() { assertRejected(request("DEPOSIT", null, "ACC1", null), "Invalid amount"); }
    /** Rejects an amount with a nonzero third decimal place. */
    @Test void tooManyDecimalsRejected() { assertRejected(request("DEPOSIT", null, "ACC1", "10.005"), "Invalid amount"); }
    /** Rejects an amount just above the maximum transaction value. */
    @Test void amountAboveLimitRejected() { assertRejected(request("DEPOSIT", null, "ACC1", "10000000.01"), "Amount exceeds limit"); }

    /** Rejects a deposit without an account to credit. */
    @Test void depositNeedsDestination() { assertRejected(request("DEPOSIT", null, null, "10"), "Missing destination account"); }
    /** Rejects a withdrawal without an account to debit. */
    @Test void withdrawalNeedsSource() { assertRejected(request("WITHDRAWAL", null, null, "10"), "Missing source account"); }
    /** Rejects a transfer missing its destination account. */
    @Test void transferNeedsBothAccounts() { assertRejected(request("TRANSFER", "ACC1", null, "10"), "Missing source or destination account"); }
    /** Rejects matching account numbers even when letter case differs. */
    @Test void transferToSameAccountRejected() { assertRejected(request("TRANSFER", "ACC1", "acc1", "10"), "Source and destination accounts must differ"); }
    /** Rejects a channel outside the supported set. */
    @Test void unknownChannelRejected() { assertRejected(new TransactionRequest("TXN1", null, "ACC1", new BigDecimal("10"), "DEPOSIT", "FAX"), "Invalid channel");}
}