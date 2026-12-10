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


/** Checks which execution failures the service retries and when it stops. */
class TransactionServiceRetryTest {
    private final TransactionExecutor executor = mock(TransactionExecutor.class);
    private final TransactionService service = new TransactionService(
            new TransactionValidator(), executor, mock(FailureRecorder.class), mock(BankTransactionRepository.class));

    /** Builds a valid deposit so each test can control the execution result. */
    private TransactionRequest deposit() {
        return new TransactionRequest("TXN-RT", null, "ACC1", new BigDecimal("10"), "DEPOSIT", "ATM");
    }

    /** Checks that a deposit succeeds on its second attempt after a lock conflict. */
    @Test
    void retriesOnceAfterADeadlockAndSucceeds() {
        doThrow(new CannotAcquireLockException("deadlock")).doNothing().when(executor).execute(any());

        TransactionResult result = service.process(deposit());

        assertEquals("SUCCESS", result.status());
        verify(executor, times(2)).execute(any());
    }

    /** Checks that three lock failures produce a failed result. */
    @Test
    void givesUpAfterThreeAttempts() {
        doThrow(new CannotAcquireLockException("deadlock")).when(executor).execute(any());

        TransactionResult result = service.process(deposit());

        assertEquals("FAILED", result.status());
        verify(executor, times(3)).execute(any());
    }

    /** Checks that an unrelated execution error ends processing on the first attempt. */
    @Test
    void doesNotRetryOtherErrors() {
        doThrow(new IllegalStateException("boom")).when(executor).execute(any());

        TransactionResult result = service.process(deposit());

        assertEquals("FAILED", result.status());
        verify(executor, times(1)).execute(any());
    }
}