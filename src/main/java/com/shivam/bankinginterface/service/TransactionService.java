package com.shivam.bankinginterface.service;

import com.shivam.bankinginterface.exception.*;
import com.shivam.bankinginterface.model.*;
import com.shivam.bankinginterface.repository.BankTransactionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Service;

import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

/** Processes transaction requests and records their outcomes. */
@Service
public class TransactionService {
    private static final Logger log = LoggerFactory.getLogger(TransactionService.class);

    private final TransactionValidator validator;
    private final TransactionExecutor executor;
    private final FailureRecorder recorder;
    private final BankTransactionRepository transactions;

    private final AtomicInteger retries = new AtomicInteger();
    private final AtomicInteger successfulRetries = new AtomicInteger();
    /** Counts additional execution attempts after lock conflicts. */
    public int getRetries() { return retries.get(); }
    /** Counts requests that succeeded on a retry. */
    public int getSuccessfulRetries() { return successfulRetries.get(); }

    /** Connects validation, balance updates, duplicate checks and failure recording. */
    public TransactionService(TransactionValidator validator, TransactionExecutor executor,
                              FailureRecorder recorder, BankTransactionRepository transactions) {
        this.validator = validator;
        this.executor = executor;
        this.recorder = recorder;
        this.transactions = transactions;
    }

    /** Adds request details to the log context and clears them when processing ends. */
    public TransactionResult process(TransactionRequest request) {
        long start = System.nanoTime();
        MDC.put("txn", String.valueOf(request.transactionId()));
        MDC.put("acct", mask(request.sourceAccount() != null ? request.sourceAccount() : request.destinationAccount()));
        MDC.put("op", String.valueOf(request.type()));
        try {
            return handle(request, start);
        } finally {
            MDC.clear();
        }
    }

    /** Checks for a duplicate, validates the request and records the outcome. */
    private TransactionResult handle(TransactionRequest request, long start) {
        String id = request.transactionId();
        if (id == null || id.isBlank()) {
            return malformed(request, "REJECTED", ErrorCategory.VALIDATION, "Missing transaction id", start);
        }
        TransactionRequest r = withChannel(request);
        if (transactions.existsByTransactionId(id)) {
            return duplicate(id, start);
        }
        try {
            validator.validate(r);
            log.debug("Validation passed");
            executeWithRetry(r);
            log.info("result=SUCCESS durationMs={} category=-", elapsedMs(start));
            return new TransactionResult(id, "SUCCESS", "Processed successfully");
        } catch (DuplicateKeyException e) {
            return duplicate(id, start);
        } catch (BankException e) {
            return recorded(r, "REJECTED", e.getCategory(), e.getMessage(), start);
        } catch (RuntimeException e) {
            log.error("Transaction failed unexpectedly", e);
            return recorded(r, "FAILED", ErrorCategory.SYSTEM_ERROR, ErrorCategory.SYSTEM_ERROR.getDefaultMessage(), start);
        }
    }

    /** Uses INTERNET when the request has no channel. */
    private TransactionRequest withChannel(TransactionRequest r) {
        if (r.channel() != null && !r.channel().isBlank()) {
            return r;
        }
        return new TransactionRequest(r.transactionId(), r.sourceAccount(), r.destinationAccount(),
                r.amount(), r.type(), "INTERNET");
    }

    /** Saves a failure, falling back to a rejected-request record if needed. */
    private TransactionResult recorded(TransactionRequest r, String status, ErrorCategory category, String reason, long start) {
        try {
            recorder.record(r, status, category, reason, elapsedMs(start));
        } catch (DuplicateKeyException e) {
            return duplicate(r.transactionId(), start);
        } catch (RuntimeException e) {
            return malformed(r, status, category, reason, start);
        }
        logOutcome(status, category, reason, start, "-");
        return new TransactionResult(r.transactionId(), status, reason);
    }

    /** Reports a repeated transaction ID and tries to audit the repeat. */
    private TransactionResult duplicate(String id, long start) {
        try {
            recorder.recordDuplicate(id, elapsedMs(start));
        } catch (RuntimeException e) {
            log.warn("Could not store duplicate audit: {}", e.getClass().getSimpleName());
        }
        log.warn("result=DUPLICATE durationMs={} category={}", elapsedMs(start), ErrorCategory.DUPLICATE_TRANSACTION);
        return new TransactionResult(id, "DUPLICATE", ErrorCategory.DUPLICATE_TRANSACTION.getDefaultMessage());
    }

    /** Returns the milliseconds since processing began. */
    private long elapsedMs(long start) {
        return (System.nanoTime() - start) / 1_000_000;
    }

    /** Hides the account number in logs, showing at most its last four characters. */
    private static String mask(String account) {
        if (account == null || account.length() <= 4) {
            return "****";
        }
        return "****" + account.substring(account.length() - 4);
    }
    /** Stores the rejected input and reports a system failure if storage fails. */
    private TransactionResult malformed(TransactionRequest r, String status, ErrorCategory category, String reason, long start) {
        try {
            String ref = recorder.recordMalformed(r, category, reason);
            logOutcome(status, category, reason, start, ref);
            return new TransactionResult(r.transactionId(), status, reason);
        } catch (RuntimeException e) {
            log.error("result=FAILED durationMs={} category={} reason=Request could not be stored",
                    elapsedMs(start), ErrorCategory.SYSTEM_ERROR);
            return new TransactionResult(r.transactionId(), "FAILED",
                    ErrorCategory.SYSTEM_ERROR.getDefaultMessage());
        }
    }
    /** Logs failures as errors and other unsuccessful outcomes as warnings. */
    private void logOutcome(String status, ErrorCategory category, String reason, long start, String requestRef) {
        String message ="result={} durationMs={} category={} reason={} requestRef={}";
        if (status.equals("FAILED")) {
            log.error(message, status, elapsedMs(start), category, reason, requestRef);
        }
        else{
            log.warn(message, status, elapsedMs(start), category, reason, requestRef);
        }
    }

    private static final int MAX_ATTEMPTS = 3;

    /** Tries execution up to three times when a database lock conflict occurs. */
    private void executeWithRetry(TransactionRequest r) {
        for (int attempt = 1; ; attempt++) {
            try {
                if (attempt > 1) retries.incrementAndGet();

                executor.execute(r);

                if (attempt > 1) {
                    successfulRetries.incrementAndGet();
                    log.warn("Retry successful | Attempt={}/{}", attempt, MAX_ATTEMPTS);
                }

                return;
            } catch (PessimisticLockingFailureException e) {
                if (attempt >= MAX_ATTEMPTS) {
                    throw e;
                }

                log.warn("Lock conflict, retrying attempt={}/{}",
                        attempt + 1, MAX_ATTEMPTS);

                try {
                    Thread.sleep(ThreadLocalRandom.current()
                            .nextLong(5, 26) * attempt);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw e;
                }
            }
        }
    }
}