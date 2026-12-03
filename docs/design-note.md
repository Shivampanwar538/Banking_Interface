# Design Note

## 1. Transaction Boundaries and Consistency

`TransactionService.process()` receives the transaction request, sets the logging context, checks for duplicate transaction IDs and validates the input.

It then calls `TransactionExecutor.execute()`, which uses Spring's `@Transactional` annotation. The balance updates, successful transaction record and audit record are saved within the same database transaction.

For a transfer, the source account is debited and the destination account is credited within a single transaction. If an error occurs during either operation, the complete transaction is rolled back. This ensures that money is not deducted from one account without being credited to the other.

A successful response is returned only after the database transaction commits.

Failed and rejected transactions are recorded separately using `FailureRecorder.record()`. This stores the transaction status, failure reason and audit details.

Requests containing invalid data that cannot be stored in the `bank_transaction` table are stored in the `rejected_request` table. Each malformed request receives a unique UUID reference, and raw input fields are limited to 100 characters.

If the database is unavailable, the system attempts to log the error. However, permanent storage of failure records cannot be guaranteed during a database outage. An exception during the initial duplicate check may also propagate to the caller.

## 2. Locking Strategy

The system uses pessimistic locking because multiple transactions may access the same bank account at the same time.

`AccountRepository.findByIdForUpdate()` uses:

```sql
SELECT ... FOR UPDATE
```

This locks the account row until the database transaction is committed or rolled back.

After acquiring the lock, the system checks the account status and available balance before updating it. Other transactions must wait until the lock is released.

This prevents:

- Lost balance updates.
- Incorrect balances during concurrent transactions.
- Withdrawals exceeding the available balance.

The database also uses a `CHECK (balance >= 0)` constraint as an additional safety measure.

### Transfer Locking

For transfers involving two accounts, the system always locks the account with the smaller account ID first, followed by the account with the larger ID.

Following the same locking order reduces the possibility of deadlocks when transactions move money in opposite directions.

However, deadlocks can still occur because of other database locks, including those on the unique transaction index. To handle such situations, `executeWithRetry()` allows a maximum of three attempts, including the initial attempt, with a short randomized delay between retries.

Each attempt runs within a fresh database transaction. Only locking-related exceptions are retried.

### Mandatory Concurrency Scenario

An account has an initial balance of ₹10,000. Two threads attempt to withdraw ₹7,000 and ₹5,000 simultaneously.

Only one withdrawal should succeed. The final balance must be either ₹3,000 or ₹5,000.

The automated concurrency test repeats this scenario to verify that the account balance remains correct.

Account status changes also use row locking. An account can only be closed when its balance is zero.

## 3. Idempotency

Idempotency ensures that the same transaction ID cannot affect account balances more than once.

The system implements this at two levels:

- **Application level:** `existsByTransactionId()` checks whether a transaction ID has already been recorded.
- **Database level:** A unique constraint on `transaction_id` prevents duplicate transaction records.

Two concurrent requests with the same transaction ID may both pass the initial application check. However, the database allows only one transaction record to be committed.

The balance changes of the duplicate transaction are rolled back, and the system returns a `DUPLICATE` response. A duplicate audit record is also attempted.

The frontend keeps the original transaction ID and request details when retrying a transaction after an uncertain response. This prevents accidental duplicate payments.

This design guarantees at-most-once monetary impact for a recorded transaction ID. It does not guarantee exactly-once delivery across distributed systems.

Malformed requests are stored separately and do not reserve a transaction ID in the main transaction table. Duplicate responses do not return the original transaction result; it can be checked through transaction history.

## 4. Database and Reporting Indexes

The database contains eight tables with primary keys, foreign keys, unique constraints and check constraints.

Java uses `BigDecimal`, while MySQL uses `DECIMAL(15,2)` for monetary values. These data types avoid floating-point precision errors.

Transaction account-number fields do not have foreign key constraints because rejected transactions may contain invalid or nonexistent account numbers. However, successful operations can only update valid, locked accounts.

### Index Selection

| Index | Purpose |
|---|---|
| Unique transaction ID | Prevents duplicate transaction records and supports transaction lookups. |
| `idx_bank_transaction_source` | Improves transaction history searches using the source account. |
| `idx_bank_transaction_destination` | Improves transaction history searches using the destination account. |
| `idx_bank_transaction_day` | Improves recent date-based dashboard reports and aggregations. |

### Query Analysis Results

| Query | Before indexing | After indexing |
|---|---:|---:|
| Individual account history | 33.7 ms | 12.2 ms |
| 15-day dashboard report (median) | 51.0 ms | 33.5 ms |
| Full-range daily aggregation | 70.0 ms | 86.5 ms |

The results show that indexes improve selective account searches and recent dashboard reports.

However, indexes do not improve every query. Reports that read a large portion of the transaction table may still require a full table scan. Customer history also required a table scan because the benchmark customer owned nearly all the synthetic accounts.

Indexes require additional storage and maintenance during insert and update operations. Therefore, only useful indexes supported by query analysis were retained.

See [Query Analysis](query-analysis.md) for detailed results.

## 5. Concurrency and Performance

The simulation uses a fixed thread pool to control the number of worker threads.

A `Semaphore` limits the number of submitted and in-flight requests, preventing excessive tasks from accumulating in the queue.

`AtomicInteger` counters safely track successful, rejected, failed and duplicate transactions across multiple threads.

The workload generator uses a fixed random seed so the same workload can be generated for different worker counts. It also directs more transactions toward a small group of accounts to test database lock contention.

The benchmark verifies:

- No account has a negative balance.
- Duplicate transactions do not affect balances twice.
- All transaction outcomes are counted correctly.
- The total balance remains consistent with successful deposits and withdrawals.

The balance verification follows this rule:

**Final total balance = Initial total balance + Successful deposits − Successful withdrawals**

Transfers do not change the total balance across all accounts.

### Performance Results

The system was tested with 50,000 transaction requests using 1, 5, 10 and 20 worker threads.

Throughput increased from approximately 126 TPS with one worker to 1,243 TPS with twenty workers.

However, increasing the number of threads also increased database lock waits. Therefore, throughput does not increase at the same rate as the number of worker threads.

An additional experiment using 2,000 accounts significantly reduced lock contention but did not improve throughput. Other possible bottlenecks, such as CPU, disk operations and connection-pool usage, were not measured separately.

See [Performance Analysis](performance-analysis.md) for detailed results.

## 6. Access Control

The application uses Spring Security for authentication and authorization, BCrypt for password hashing and CSRF protection for state-changing requests.

`AccessGuard` provides additional account ownership and branch-level authorization checks.

The system supports three roles:

| Role | Permissions |
|---|---|
| ADMIN | Manage branches and staff, view bank-wide reports and transaction history. |
| BRANCH_MANAGER | Manage accounts and customers within their branch, perform authorized transactions and view branch reports. |
| CUSTOMER | View their own accounts, perform transactions and access their transaction history. |

Administrators cannot perform deposits, withdrawals or transfers.

Branch managers can perform withdrawals and transfers from accounts belonging to their branch and deposit into accounts within their branch.

Customers can withdraw or transfer money from their own accounts. Transfers to other valid accounts are permitted.

The profile section retrieves information using the authenticated user's identity. Users cannot request another user's profile by changing the Customer ID or Branch ID.

Customer IDs are displayed to authorized staff within their permitted scope.

## 7. Logging and Error Handling

The application uses SLF4J and Logback for structured logging.

MDC (Mapped Diagnostic Context) adds transaction-related information to log messages, including:

- Timestamp.
- Transaction ID.
- Masked account identifier.
- Thread name.
- Transaction type.
- Transaction outcome.
- Processing duration.
- Error category.

Custom exceptions are used to handle insufficient balances, invalid accounts, inactive accounts, invalid transactions and duplicate transactions.

Transaction audit records provide a permanent record of processing outcomes, while application logs help investigate errors and understand system behaviour.

Authorization failures occurring before the transaction reaches the service are handled as HTTP security errors rather than recorded banking transactions.

Passwords and other sensitive information should not be included in logs. Only sanitized sample logs should be uploaded to GitHub.

## 8. Assumptions and Limitations

- The application is a banking system prototype designed for demonstration and assessment.
- UPI, ATM, mobile banking and internet banking are simulated transaction channels.
- No real payment gateway or banking network is connected.
- Branch managers can open accounts through the walk-in registration process.
- Customer signup and account approval workflows are not implemented in the current version.
- Manager-initiated transactions do not require separate customer approval.
- Demo login generation is an optional local database setup utility.
- Production-level banking regulations, payment settlement and regulatory compliance are outside the current project scope.