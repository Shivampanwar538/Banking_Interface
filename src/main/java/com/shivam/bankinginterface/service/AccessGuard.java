package com.shivam.bankinginterface.service;

import com.shivam.bankinginterface.model.Account;
import com.shivam.bankinginterface.model.AppUser;
import com.shivam.bankinginterface.model.TransactionRequest;
import com.shivam.bankinginterface.repository.AccountRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.Objects;

/** Checks which accounts, customers and reports a user may access. */
@Component
public class AccessGuard {
    private static final String ADMIN = "ADMIN";
    private static final String MANAGER = "BRANCH_MANAGER";
    private static final String CUSTOMER = "CUSTOMER";

    private final AccountRepository accounts;

    /** Uses account records to check ownership and branch membership. */
    public AccessGuard(AccountRepository accounts) {
        this.accounts = accounts;
    }

    /** Returns the manager's branch ID or null for an administrator's bank-wide report. */
    public Long reportBranch(AppUser user) {
        if (ADMIN.equals(user.role())) {
            return null;
        }
        if (MANAGER.equals(user.role())) {
            return user.branchId();
        }
        throw denied();
    }

    /** Checks account access against the user's role, branch or customer ID. */
    public void checkAccount(AppUser user, String accountNumber) {
        if (ADMIN.equals(user.role())) {
            return;
        }
        Account account = accounts.findByAccountNumber(accountNumber).orElseThrow(AccessGuard::denied);
        boolean allowed = (MANAGER.equals(user.role()) && Objects.equals(account.branchId(), user.branchId()))
                || (CUSTOMER.equals(user.role()) && Objects.equals(account.customerId(), user.customerId()));
        if (!allowed) {
            throw denied();
        }
    }

    /** Checks whether the user may view this customer's history. */
    public void checkCustomer(AppUser user, long customerId) {
        if (ADMIN.equals(user.role())) {
            return;
        }
        boolean allowed = (MANAGER.equals(user.role()) && accounts.customerHasAccountInBranch(customerId, user.branchId()))
                || (CUSTOMER.equals(user.role()) && Objects.equals(user.customerId(), customerId));
        if (!allowed) {
            throw denied();
        }
    }

    /** Checks the deposit destination or the source of a withdrawal or transfer. */
    public void checkSubmit(AppUser user, TransactionRequest request) {
        if (!MANAGER.equals(user.role()) && !CUSTOMER.equals(user.role())) {
            throw denied();
        }
        String account = "DEPOSIT".equals(request.type()) ? request.destinationAccount() : request.sourceAccount();
        if (account != null && !account.isBlank()) {
            checkAccount(user, account);
        }
    }

    /** Creates the shared access-denied error. */
    private static AccessDeniedException denied() {
        return new AccessDeniedException("Not allowed");
    }
}