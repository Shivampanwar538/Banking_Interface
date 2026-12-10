package com.shivam.bankinginterface.controller;

import com.shivam.bankinginterface.model.AppUser;
import com.shivam.bankinginterface.model.TransactionRequest;
import com.shivam.bankinginterface.model.TransactionResult;
import com.shivam.bankinginterface.security.AppUserDetails;
import com.shivam.bankinginterface.service.AccessGuard;
import com.shivam.bankinginterface.service.TransactionService;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;


/** Checks HTTP status codes and permissions for transaction submissions. */
class TransactionControllerTest {
    private final TransactionService service = mock(TransactionService.class);
    private final AccessGuard guard = mock(AccessGuard.class);
    private final TransactionController controller = new TransactionController(service, guard);
    private final AppUserDetails me = new AppUserDetails(new AppUser(1, "customer", "x", "CUSTOMER", 2L, null, false));
    /** Builds a deposit request for the controller tests. */
    private TransactionRequest request() {
        return new TransactionRequest("T1", null, "ACC1", new BigDecimal("10"), "DEPOSIT", "ATM");
    }

    /** Returns the HTTP status for a chosen transaction outcome. */
    private int statusFor(String outcome) {
        when(service.process(any())).thenReturn(new TransactionResult("T1", outcome, "reason"));
        return controller.submit(me, request()).getStatusCode().value();
    }

    /** Expects HTTP 200 for a successful transaction. */
    @Test void successIs200() { assertEquals(200, statusFor("SUCCESS")); }
    /** Expects HTTP 200 when the transaction ID has already been processed. */
    @Test void duplicateIs200() { assertEquals(200, statusFor("DUPLICATE")); }
    /** Expects HTTP 422 when a transaction breaks a business rule. */
    @Test void rejectedIs422() { assertEquals(422, statusFor("REJECTED")); }
    /** Expects HTTP 500 when processing fails. */
    @Test void failedIs500() { assertEquals(500, statusFor("FAILED")); }

    /** Checks that a denied request stops before processing. */
    @Test
    void deniedRequestNeverReachesTheService() {
        doThrow(new AccessDeniedException("no")).when(guard).checkSubmit(any(), any());

        assertThrows(AccessDeniedException.class, () -> controller.submit(me, request()));

        verify(service, never()).process(any());
    }
}