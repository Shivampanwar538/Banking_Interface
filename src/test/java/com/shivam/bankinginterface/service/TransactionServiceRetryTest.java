package com.shivam.bankinginterface.service;

import com.shivam.bankinginterface.model.TransactionRequest;
import com.shivam.bankinginterface.model.TransactionResult;
import com.shivam.bankinginterface.repository.BankTransactionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * WHAT WE TEST: a deadlock victim is retried a bounded number of times, and other errors are not retried.
 * WITH WHAT: plain JUnit with Mockito mocks standing in for the executor, recorder and repository; no Spring, no database.
 */
class TransactionServiceRetryTest {
    private final TransactionExecutor executor = mock(TransactionExecutor.class);
    private final TransactionService service = new TransactionService(
            new TransactionValidator(), executor, mock(FailureRecorder.class), mock(BankTransactionRepository.class));

    private TransactionRequest deposit() {
        return new TransactionRequest("TXN-RT", null, "ACC1", new BigDecimal("10"), "DEPOSIT", "ATM");
    }

    // one deadlock, then success: the request runs again and succeeds
    @Test
    void retriesOnceAfterADeadlockAndSucceeds() {
        doThrow(new CannotAcquireLockException("deadlock")).doNothing().when(executor).execute(any());

        TransactionResult result = service.process(deposit());

        assertEquals("SUCCESS", result.status());
        verify(executor, times(2)).execute(any());
    }

    // deadlock every time: three attempts, then FAILED
    @Test
    void givesUpAfterThreeAttempts() {
        doThrow(new CannotAcquireLockException("deadlock")).when(executor).execute(any());

        TransactionResult result = service.process(deposit());

        assertEquals("FAILED", result.status());
        verify(executor, times(3)).execute(any());
    }

    // any other error is not a deadlock, so it is not retried
    @Test
    void doesNotRetryOtherErrors() {
        doThrow(new IllegalStateException("boom")).when(executor).execute(any());

        TransactionResult result = service.process(deposit());

        assertEquals("FAILED", result.status());
        verify(executor, times(1)).execute(any());
    }
}