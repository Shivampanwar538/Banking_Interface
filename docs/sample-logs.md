# Structured log evidence

The source archive excludes `logs/` via `.gitignore`; no actual log file was supplied with this snapshot. Capture representative, genuine local log lines before submission. Do not invent timestamps or durations.

## Configuration

- Runtime log: `logs/bank.log`; test log: `logs/bank-test.log`.
- File pattern in `application.properties`: timestamp, level, thread, transaction ID (`txn`), masked account (`acct`), operation (`op`), logger, message and exception trace.
- `TransactionService` uses MDC for transaction context and clears it in `finally`. Success is INFO, business rejection and duplicate are WARN, unexpected failures are ERROR, validation success is DEBUG.
- File logs provide richer context than the intentionally concise console format. Raw logs are excluded from Git; commit only reviewed excerpts.

## Capture real samples (PowerShell)

Stop the running application if needed and verify that the isolated test database is initialized as described in the README. Run from the project root, with `DB_PASSWORD` available and no datasource override to the main database.

```powershell
.\mvnw.cmd test "-Dtest=TransactionServiceTest,TransferRollbackTest,ConcurrencyTest,TransactionServiceRetryTest"
```

For an unambiguous sample, archive the old `logs/bank-test.log` before running the command (with the app stopped). Confirm the Maven result and inspect the new file:

```powershell
Select-String -Path logs/bank-test.log -Pattern 'result=SUCCESS','result=REJECTED','result=DUPLICATE','result=FAILED','Lock conflict','Retry successful' | Select-Object -Last 30
```

To retain a small representative sample, select recent lines for each outcome separately:

```powershell
$patterns = 'result=SUCCESS','result=REJECTED','result=DUPLICATE','result=FAILED'
$lines = foreach ($pattern in $patterns) {
    Select-String -Path logs/bank-test.log -SimpleMatch $pattern |
        Select-Object -Last 3 | ForEach-Object { $_.Line }
}
$lines | Set-Content -Encoding utf8 docs/sample-logs.txt
```

Review the file for credentials, personal information, unmasked account identifiers or exception text before committing. Remove or redact sensitive material while preserving status, timing, thread, transaction ID and error category. If the file contains no real `FAILED` line, inspect `TransferRollbackTest` and the full log; do not add a fabricated event. Verify the sample corresponds to the latest intended test execution, rather than old accumulated runs.

## How to read the log

| Outcome | Expected message fields |
|---|---|
| SUCCESS | `result=SUCCESS durationMs=... category=-` |
| REJECTED | `result=REJECTED durationMs=... category=... reason=... requestRef=...` |
| DUPLICATE | `result=DUPLICATE durationMs=... category=DUPLICATE_TRANSACTION` |
| FAILED | `result=FAILED durationMs=... category=SYSTEM_ERROR ...` |

These are **message format examples, not execution evidence**. The actual submitted evidence is the generated `sample-logs.txt`. For additional traceability, inspect `transaction_audit`, `failed_transaction` and `rejected_request` in the demo database after submitting transactions. Integration tests may clean up their database records even though logs remain.
