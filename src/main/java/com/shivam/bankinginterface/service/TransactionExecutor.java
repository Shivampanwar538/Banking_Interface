package com.shivam.bankinginterface.service;

import com.shivam.bankinginterface.exception.*;
import com.shivam.bankinginterface.model.*;
import com.shivam.bankinginterface.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Applies balance changes and saves the successful transaction in one database transaction. */
@Service
public class TransactionExecutor {
    private final AccountRepository accounts;
    private final BankTransactionRepository transactions;
    private final TransactionAuditRepository audits;

    /** Connects account updates with transaction and audit records. */
    public TransactionExecutor(AccountRepository accounts, BankTransactionRepository transactions,
                               TransactionAuditRepository audits) {
        this.accounts = accounts;
        this.transactions = transactions;
        this.audits = audits;
    }

    /** Updates balances and commits the transaction record and audit entry together. */
    @Transactional
    public void execute(TransactionRequest r) {
        long start = System.nanoTime();
        switch (r.type()) {
            case "DEPOSIT" -> deposit(r);
            case "WITHDRAWAL" -> withdraw(r);
            case "TRANSFER" -> transfer(r);
            default -> throw new IllegalStateException("Unsupported transaction type");
        }

        transactions.insert(new BankTransaction(r.transactionId(), r.type(), r.channel(),
                r.sourceAccount(), r.destinationAccount(), r.amount(), "SUCCESS"));
        long ms = (System.nanoTime() - start) / 1_000_000;
        audits.insert(new TransactionAudit(r.transactionId(), "SUCCESS", Thread.currentThread().getName(), ms));
    }

    /** Looks up the internal account ID for an account number. */
    private long idOf(String accountNumber) {
        return accounts.findByAccountNumber(accountNumber)
                .orElseThrow(AccountNotFoundException::new)
                .accountId();
    }

    /** Locks the account row and checks that it is active. */
    private Account lockActive(long accountId) {
        Account locked = accounts.findByIdForUpdate(accountId)
                .orElseThrow(AccountNotFoundException::new);
        if (!locked.status().equals("ACTIVE")) {
            throw new AccountNotActiveException("Account is " + locked.status().toLowerCase());
        }
        return locked;
    }

    /** Finds and locks an active account by its public number. */
    private Account lockActiveAccount(String accountNumber) {
        return lockActive(idOf(accountNumber));
    }

    /** Adds the amount to the locked destination account. */
    private void deposit(TransactionRequest r) {
        Account account = lockActiveAccount(r.destinationAccount());
        accounts.addToBalance(account.accountId(), r.amount());
    }

    /** Debits the locked source account if its balance covers the amount. */
    private void withdraw(TransactionRequest r) {
        Account account = lockActiveAccount(r.sourceAccount());
        if (account.balance().compareTo(r.amount()) < 0) {
            throw new InsufficientBalanceException();
        }
        accounts.addToBalance(account.accountId(), r.amount().negate());
    }

    /** Locks both accounts in ID order to reduce deadlocks before moving the money. */
    private void transfer(TransactionRequest r) {
        long sourceId = idOf(r.sourceAccount());
        long destinationId = idOf(r.destinationAccount());

        if (sourceId == destinationId) {
            throw new InvalidTransactionException("Source and destination accounts must differ");
        }

        Account first = lockActive(Math.min(sourceId, destinationId));
        Account second = lockActive(Math.max(sourceId, destinationId));
        Account source = first.accountId() == sourceId ? first : second;

        if (source.balance().compareTo(r.amount()) < 0) {
            throw new InsufficientBalanceException();
        }
        accounts.addToBalance(source.accountId(), r.amount().negate());
        accounts.addToBalance(destinationId, r.amount());
    }

}