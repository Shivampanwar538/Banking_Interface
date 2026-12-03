package com.shivam.bankinginterface.service;

import com.shivam.bankinginterface.exception.BadRequestException;
import com.shivam.bankinginterface.exception.ConflictException;
import com.shivam.bankinginterface.model.Account;
import com.shivam.bankinginterface.model.AppUser;
import com.shivam.bankinginterface.repository.AccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;


class AccountServiceTest {
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final AccountService service = new AccountService(accounts);
    private final AppUser manager = new AppUser(2, "mgr", "x", "BRANCH_MANAGER", null, 7L, false);

    private void stub(String status, String balance, long branchId) {
        Account account = new Account(10, 5, branchId, "ACC1", new BigDecimal(balance), status);
        when(accounts.findByAccountNumber("ACC1")).thenReturn(Optional.of(account));
        when(accounts.findByIdForUpdate(10)).thenReturn(Optional.of(account));
    }

    @Test
    void freezeAndUnfreeze() {
        stub("ACTIVE", "5", 7);
        assertEquals("FROZEN", service.changeStatus(manager, "ACC1", "FREEZE"));
        verify(accounts).updateStatus(10, "FROZEN");

        stub("FROZEN", "5", 7);
        assertEquals("ACTIVE", service.changeStatus(manager, "ACC1", "UNFREEZE"));
        verify(accounts).updateStatus(10, "ACTIVE");
    }

    @Test
    void wrongStateIsAConflict() {
        stub("ACTIVE", "5", 7);

        assertThrows(ConflictException.class, () -> service.changeStatus(manager, "ACC1", "UNFREEZE"));

        verify(accounts, never()).updateStatus(anyLong(), anyString());
    }

    @Test
    void closeNeedsAZeroBalance() {
        stub("ACTIVE", "5", 7);
        assertThrows(ConflictException.class, () -> service.changeStatus(manager, "ACC1", "CLOSE"));

        stub("ACTIVE", "0.00", 7);
        assertEquals("CLOSED", service.changeStatus(manager, "ACC1", "CLOSE"));
    }

    @Test
    void otherBranchAndNonManagersAreDenied() {
        stub("ACTIVE", "0", 8);
        assertThrows(AccessDeniedException.class, () -> service.changeStatus(manager, "ACC1", "FREEZE"));

        AppUser admin = new AppUser(1, "admin", "x", "ADMIN", null, null, false);
        assertThrows(AccessDeniedException.class, () -> service.changeStatus(admin, "ACC1", "FREEZE"));
    }

    @Test
    void unknownAccountAndActionAreBadRequests() {
        assertThrows(BadRequestException.class, () -> service.changeStatus(manager, "NOPE", "FREEZE"));

        stub("ACTIVE", "0", 7);
        assertThrows(BadRequestException.class, () -> service.changeStatus(manager, "ACC1", "EXPLODE"));
    }
}