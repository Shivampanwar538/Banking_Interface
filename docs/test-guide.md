# Mandatory tests and assessment evidence

Source snapshot: `bd1108250a9125e3c8a206194a1ad1844ccde5b3`. Mapped from the written assignment (sections 6–8, 10 and 13), candidate briefing and meeting transcript. Source inspection confirms that the tests exist; it is not a new successful test execution.

All Java test paths below are relative to `src/test/java/com/shivam/bankinginterface/`. Run commands from the project root in Windows PowerShell, with `DB_PASSWORD` set and the isolated `bankinginterface_test` schema freshly initialized from v1–v5. Do not override the test datasource to the main demonstration schema. Keep test execution sequential: integration tests reset shared seed records.

## Required scenarios

| Requirement | File and method | What is asserted |
|---|---|---|
| Competing withdrawals | `service/ConcurrencyTest.java` — `onlyOneOfTwoCompetingWithdrawalsSucceeds` | 100 rounds, two synchronized workers, initial ₹10,000; ₹7,000 and ₹5,000 withdrawals; one success and one insufficient-balance rejection, balance ₹3,000 or ₹5,000, one audit per ID |
| Concurrent duplicate IDs | `service/ConcurrencyTest.java` — `sameTransactionIdSentTwiceAtOnceChangesBalanceOnce` | 100 rounds; one success, one duplicate, one booking, two audits, ₹9,000 balance after a ₹1,000 withdrawal |
| Sequential duplicate IDs | `service/TransactionServiceTest.java` — `duplicateDoesNotChangeTheBalanceTwice` | Same ID submitted again without a second balance change |
| Database uniqueness | `repository/BankTransactionRepositoryTest.java` — `duplicateTransactionIdIsRefused` | Duplicate insert fails |
| Transfer lock order / consistency | `service/ConcurrencyTest.java` — `oppositeTransfersAtTheSameTimeBothSucceed` | 100 rounds; opposite ₹100 transfers succeed and original balances are preserved |
| Atomic rollback and failure audit | `service/TransferRollbackTest.java` — `failureAfterTheDebitUndoesTheDebitAndIsRecorded` | Destination credit overflows DECIMAL(15,2); source debit rolls back; both balances unchanged; FAILED, SYSTEM_ERROR and FAILED audit persisted. Requires MySQL strict mode |
| Performance and correctness | `simulation/BenchmarkTest.java` — `engineStaysCorrectAndWeMeasureThroughput` | 500-request warm-up; 50,000 requests each at 1, 5, 10, 20 workers; total outcomes, planned duplicates, zero FAILED, nonnegative balances, aggregate conservation; records TPS, duration, retries, lock waits |

```powershell
.\mvnw.cmd test "-Dtest=ConcurrencyTest#onlyOneOfTwoCompetingWithdrawalsSucceeds"
.\mvnw.cmd test "-Dtest=ConcurrencyTest#sameTransactionIdSentTwiceAtOnceChangesBalanceOnce"
.\mvnw.cmd test "-Dtest=TransactionServiceTest#duplicateDoesNotChangeTheBalanceTwice"
.\mvnw.cmd test "-Dtest=ConcurrencyTest#oppositeTransfersAtTheSameTimeBothSucceed"
.\mvnw.cmd test "-Dtest=TransferRollbackTest"
.\mvnw.cmd test "-Dtest=BenchmarkTest" "-Dbenchmark=true"
```

For all normal tests together: ` .\mvnw.cmd test`. The benchmark and both demo generators are opt-in, so they should be skipped by the normal suite. The two demo generators are not assignment correctness tests.

## Supporting coverage

| Area | Test classes |
|---|---|
| Deposit, withdrawal, transfer, unknown/frozen account and insufficient funds | `service/TransactionExecutorTest.java`, `service/TransactionServiceTest.java` |
| Invalid types, amount, channel and account fields | `service/TransactionValidatorTest.java` |
| Error categories, malformed requests and failure recording | `exception/BankExceptionTest.java`, `service/FailureRecorderTest.java`, `repository/RejectedRequestRepositoryTest.java`, `repository/FailedTransactionRepositoryTest.java`, `repository/TransactionAuditRepositoryTest.java` |
| Bounded lock retries | `service/TransactionServiceRetryTest.java` — `retriesOnceAfterADeadlockAndSucceeds`, `givesUpAfterThreeAttempts`, `doesNotRetryOtherErrors` |
| Simulation correctness | `simulation/SimulationSmokeTest.java` — `smallRunKeepsTheBooksConsistent`; `WorkloadGeneratorTest.java`, `SimulationRunnerTest.java` |
| Reporting and branch scope | `repository/ReportRepositoryTest.java` |
| Roles, ownership, login, CSRF, profile, password changes | `service/AccessGuardTest.java`, `security/AuthHttpTest.java`, `security/PasswordToolsTest.java`, `controller/TransactionControllerTest.java` |
| Walk-in onboarding, additional accounts and account status | `service/OnboardingServiceTest.java`, `service/AccountServiceTest.java` |

`ReportRepositoryTest` covers top accounts, failures by reason, daily amount, busy accounts, customer history, account history, dashboard and audit scope. The assignment's SQL evidence is in [query-analysis.md](query-analysis.md), not a JUnit test; raw plans are not included in the inspected archive. Performance evidence is in [benchmark-results.md](benchmark-results.md) and [performance-analysis.md](performance-analysis.md). These are historical results; rerunning is useful for evidence from the latest commit.

## Final evidence checklist

- Verify fresh setup from [README](../README.md) using separate databases.
- Run the full ordinary test suite and retain Maven/Surefire results (in `target/surefire-reports/`).
- Run the benchmark with default worker counts and retain the appended measurements; do not replace previous results. Review the comparative analysis if new results differ.
- Capture actual structured log excerpts following [sample-logs.md](sample-logs.md).
- Verify the five required reports on the staff UI, including customer history on the History page. Verify role restrictions, the authenticated homepage, profile access and logout manually.
- Verify Mermaid diagrams render in GitHub. Do not commit passwords, exports or database dumps.

Do not report tests as passed until they actually pass in the local environment. The uploaded archive does not include Surefire reports or runtime logs.
