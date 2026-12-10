package com.shivam.bankinginterface.service;

import com.shivam.bankinginterface.model.Account;
import com.shivam.bankinginterface.model.AppUser;
import com.shivam.bankinginterface.model.TransactionRequest;
import com.shivam.bankinginterface.repository.AccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;


/** Checks report visibility and transaction permissions for each banking role. */
class AccessGuardTest {
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final AccessGuard guard = new AccessGuard(accounts);

    private final AppUser admin = new AppUser(1, "admin", "x", "ADMIN", null, null, false);
    private final AppUser manager = new AppUser(2, "mgr", "x", "BRANCH_MANAGER", null, 7L, false);
    private final AppUser customer = new AppUser(3, "cust", "x", "CUSTOMER", 5L, null, false);

    /** Makes the account lookup return the chosen owner and branch. */
    private void stub(String number, long customerId, long branchId) {
        when(accounts.findByAccountNumber(number)).thenReturn(
                Optional.of(new Account(10, customerId, branchId, number, BigDecimal.ZERO, "ACTIVE")));
    }

    /** Builds an ATM request for the chosen operation and accounts. */
    private TransactionRequest request(String type, String source, String destination) {
        return new TransactionRequest("T1", source, destination, BigDecimal.TEN, type, "ATM");
    }

    /** Checks that administrator reports have no branch filter. */
    @Test void adminSeesAllBranches() { assertNull(guard.reportBranch(admin)); }
    /** Checks that a manager's reports use their own branch ID. */
    @Test void managerReportsAreLimitedToTheirBranch() { assertEquals(Long.valueOf(7), guard.reportBranch(manager)); }
    /** Checks that customers cannot open branch or bank-wide reports. */
    @Test void customerHasNoAggregateReports() {
        assertThrows(AccessDeniedException.class, () -> guard.reportBranch(customer));
    }

    /** Checks account access for the owner and another customer. */
    @Test
    void customerSeesOnlyOwnAccounts() {
        stub("OWN", 5, 1);
        stub("OTHER", 6, 1);

        assertDoesNotThrow(() -> guard.checkAccount(customer, "OWN"));
        assertThrows(AccessDeniedException.class, () -> guard.checkAccount(customer, "OTHER"));
    }

    /** Checks manager access to accounts inside and outside their branch. */
    @Test
    void managerSeesOnlyTheirBranchAccounts() {
        stub("HERE", 6, 7);
        stub("ELSEWHERE", 6, 8);

        assertDoesNotThrow(() -> guard.checkAccount(manager, "HERE"));
        assertThrows(AccessDeniedException.class, () -> guard.checkAccount(manager, "ELSEWHERE"));
    }

    /** Checks that a customer cannot view an unknown account. */
    @Test
    void unknownAccountIsDeniedForNonAdmins() {
        assertThrows(AccessDeniedException.class, () -> guard.checkAccount(customer, "NOPE"));
    }
    /** Checks that an administrator's account access skips the ownership lookup. */
    @Test
    void adminNeedsNoLookup() {
        assertDoesNotThrow(() -> guard.checkAccount(admin, "ANY"));

        verifyNoInteractions(accounts);
    }

    /** Checks that a customer can request only their own history. */
    @Test
    void customerSeesOnlyTheirOwnHistory() {
        assertDoesNotThrow(() -> guard.checkCustomer(customer, 5));
        assertThrows(AccessDeniedException.class, () -> guard.checkCustomer(customer, 6));
    }
    /** Checks that managers need a branch link to view a customer's history. */
    @Test
    void managerSeesCustomersOfTheirBranch() {
        when(accounts.customerHasAccountInBranch(6, 7)).thenReturn(true);

        assertDoesNotThrow(() -> guard.checkCustomer(manager, 6));
        assertThrows(AccessDeniedException.class, () -> guard.checkCustomer(manager, 9));
    }

    /** Checks ownership of the destination on customer deposits. */
    @Test
    void customerMayDepositOnlyIntoOwnAccount() {
        stub("OWN", 5, 1);
        stub("OTHER", 6, 1);

        assertDoesNotThrow(() -> guard.checkSubmit(customer, request("DEPOSIT", null, "OWN")));
        assertThrows(AccessDeniedException.class, () -> guard.checkSubmit(customer, request("DEPOSIT", null, "OTHER")));
    }
    /** Checks that a customer can send from their own account to another customer's account. */
    @Test
    void customerMayTransferOnlyFromOwnAccountButToAnyone() {
        stub("OWN", 5, 1);
        stub("OTHER", 6, 1);

        assertDoesNotThrow(() -> guard.checkSubmit(customer, request("TRANSFER", "OWN", "OTHER")));
        assertThrows(AccessDeniedException.class,
                () -> guard.checkSubmit(customer, request("TRANSFER", "OTHER", "OWN")));
    }
    /** Checks that the access guard leaves missing deposit details to validation. */
    @Test
    void aMissingAccountIsLeftToTheValidator() {
        assertDoesNotThrow(() -> guard.checkSubmit(customer, request("DEPOSIT", null, null)));
    }
    /** Checks that all three transaction types are denied before account lookup. */
    @Test
    void adminCannotSubmitTransactions() {
        assertThrows(AccessDeniedException.class,
                () -> guard.checkSubmit(admin, request("DEPOSIT", null, "ANY")));

        assertThrows(AccessDeniedException.class,
                () -> guard.checkSubmit(admin, request("WITHDRAWAL", "ANY", null)));

        assertThrows(AccessDeniedException.class,
                () -> guard.checkSubmit(admin, request("TRANSFER", "ANY", "OTHER")));

        verifyNoInteractions(accounts);
    }
    /** Checks that managers can withdraw only from accounts in their branch. */
    @Test
    void managerMaySubmitOnlyFromOwnBranch() {
        stub("HERE", 6, 7);
        stub("ELSEWHERE", 6, 8);

        assertDoesNotThrow(() -> guard.checkSubmit(
                manager, request("WITHDRAWAL", "HERE", null)));

        assertThrows(AccessDeniedException.class,
                () -> guard.checkSubmit(
                        manager, request("WITHDRAWAL", "ELSEWHERE", null)));
    }
}