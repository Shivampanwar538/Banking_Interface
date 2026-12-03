package com.shivam.bankinginterface.service;

import com.shivam.bankinginterface.model.Account;
import com.shivam.bankinginterface.model.AppUser;
import com.shivam.bankinginterface.model.TransactionRequest;
import com.shivam.bankinginterface.repository.AccountRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.Objects;

@Component
public class AccessGuard {
    private static final String ADMIN = "ADMIN";
    private static final String MANAGER = "BRANCH_MANAGER";
    private static final String CUSTOMER = "CUSTOMER";

    private final AccountRepository accounts;

    public AccessGuard(AccountRepository accounts) {
        this.accounts = accounts;
    }

    public Long reportBranch(AppUser user) {
        if (ADMIN.equals(user.role())) {
            return null;
        }
        if (MANAGER.equals(user.role())) {
            return user.branchId();
        }
        throw denied();
    }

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

    public void checkSubmit(AppUser user, TransactionRequest request) {
        if (!MANAGER.equals(user.role()) && !CUSTOMER.equals(user.role())) {
            throw denied();
        }
        String account = "DEPOSIT".equals(request.type()) ? request.destinationAccount() : request.sourceAccount();
        if (account != null && !account.isBlank()) {
            checkAccount(user, account);
        }
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("Not allowed");
    }
}