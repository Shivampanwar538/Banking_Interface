package com.shivam.bankinginterface.service;

import com.shivam.bankinginterface.exception.ErrorCategory;
import com.shivam.bankinginterface.model.*;
import com.shivam.bankinginterface.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class FailureRecorder {
    private final BankTransactionRepository transactions;
    private final FailedTransactionRepository failures;
    private final TransactionAuditRepository audits;
    private final RejectedRequestRepository rejectedRequests;

    public FailureRecorder(BankTransactionRepository transactions, FailedTransactionRepository failures, TransactionAuditRepository audits, RejectedRequestRepository rejectedRequests) {
        this.transactions = transactions;
        this.failures = failures;
        this.audits = audits;
        this.rejectedRequests = rejectedRequests;
    }

    @Transactional
    public void record(TransactionRequest r, String status, ErrorCategory category, String reason, long durationMs) {
        transactions.insert(new BankTransaction(r.transactionId(), r.type(), r.channel(), r.sourceAccount(),
                r.destinationAccount(), r.amount(), status));
        failures.insert(new FailedTransaction(r.transactionId(), category.name(), reason));
        audits.insert(new TransactionAudit(r.transactionId(), status, Thread.currentThread().getName(), durationMs));
    }

    @Transactional
    public void recordDuplicate(String transactionId, long durationMs) {
        audits.insert(new TransactionAudit(transactionId, "DUPLICATE", Thread.currentThread().getName(), durationMs));
    }

    @Transactional
    public String recordMalformed(TransactionRequest r, ErrorCategory category, String reason) {
        String ref = UUID.randomUUID().toString();
        String amount = r.amount() == null ? null : r.amount().toPlainString();
        rejectedRequests.insert(new RejectedRequest(ref, cut(r.transactionId()), cut(r.type()), cut(r.channel()),
                cut(r.sourceAccount()), cut(r.destinationAccount()), cut(amount), category.name(), reason));
        return ref;
    }

    private static String cut(String s) {
        return s != null && s.length() > 100 ? s.substring(0, 100) : s;
    }
}