package com.shivam.bankinginterface.service;

import com.shivam.bankinginterface.exception.BadRequestException;
import com.shivam.bankinginterface.exception.ConflictException;
import com.shivam.bankinginterface.model.Account;
import com.shivam.bankinginterface.model.AppUser;
import com.shivam.bankinginterface.repository.AccountRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

/** Enforces the rules for freezing, unfreezing and closing accounts. */
@Service
public class AccountService {
    private final AccountRepository accounts;

    /** Uses the account repository to lock accounts and save status changes. */
    public AccountService(AccountRepository accounts) {
        this.accounts = accounts;
    }

    /** Locks the account and applies a valid status change for its branch manager. */
    @Transactional
    public String changeStatus(AppUser actor, String accountNumber, String action) {
        if (!"BRANCH_MANAGER".equals(actor.role())) {
            throw new AccessDeniedException("Only branch managers change account status");
        }
        if (action == null) {
            throw new BadRequestException("Unknown action");
        }
        Account found = accounts.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new BadRequestException("Account not found"));
        if (!Objects.equals(found.branchId(), actor.branchId())) {
            throw new AccessDeniedException("Not your branch");
        }
        Account account = accounts.findByIdForUpdate(found.accountId())
                .orElseThrow(() -> new BadRequestException("Account not found"));

        String target = switch (action) {
            case "FREEZE" -> {
                require(account.status().equals("ACTIVE"), "Only an active account can be frozen");
                yield "FROZEN";
            }
            case "UNFREEZE" -> {
                require(account.status().equals("FROZEN"), "Only a frozen account can be unfrozen");
                yield "ACTIVE";
            }
            case "CLOSE" -> {
                require(!account.status().equals("CLOSED"), "The account is already closed");
                require(account.balance().signum() == 0, "Only an account with a zero balance can be closed");
                yield "CLOSED";
            }
            default -> throw new BadRequestException("Unknown action");
        };
        accounts.updateStatus(account.accountId(), target);
        return target;
    }

    /** Reports a conflict when the account's current state prevents the action. */
    private static void require(boolean ok, String message) {
        if (!ok) {
            throw new ConflictException(message);
        }
    }
}

