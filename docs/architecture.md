# Architecture

The Spring Boot application serves the static frontend and JSON REST APIs. The simulator bypasses HTTP and invokes the same transaction service, allowing the benchmark to measure the engine and database rather than browser/network overhead.

```mermaid
flowchart TD
    UI["Browser: HTML / CSS / JavaScript / Chart.js; profile and dashboards"] --> SEC["Spring Security: session, CSRF, roles"]
    SEC --> TC["TransactionController + AccessGuard"]
    SEC --> RC["ReportController + AccountController"]
    SEC --> UC["AuthController + UserController"]
    WG["WorkloadGenerator: deterministic requests"] --> SR["SimulationRunner: fixed thread pool + semaphore"]
    SR --> TS["TransactionService: duplicate check, validation, retries"]
    TC --> TS
    TS --> V[TransactionValidator]
    TS --> EX["TransactionExecutor: monetary transaction"]
    TS --> FR["FailureRecorder: separate recording transaction"]
    RC --> RP[ReportRepository]
    RC --> AS[AccountService]
    UC --> OS["OnboardingService / authentication"]
    UC --> PR["OnboardingRepository: self-profile queries"]
    PR --> DB
    EX --> DAO["JdbcTemplate repositories"]
    FR --> DAO
    TS --> DAO
    AS --> DAO
    OS --> DAO
    RP --> DB[("MySQL 8 / InnoDB")]
    DAO --> DB
    TS -. MDC and outcomes .-> LOG["SLF4J / Logback file and console"]
    SR -. run counters .-> E["JUnit benchmark results"]
```

## Monetary transaction lifecycle

```mermaid
flowchart TD
    A["Authorized request or simulator input"] --> B{Transaction ID present?}
    B -->|No| M["Record malformed request"]
    B -->|Yes| C["Default missing channel to INTERNET"]
    C --> D{ID already booked?}
    D -->|Lookup fails| ERR["Exception propagates to API or simulator"]
    D -->|Yes| DUP["Record duplicate audit if possible; return DUPLICATE"]
    D -->|No| V[Validate type, channel, amount and required accounts]
    V -->|Valid| TX["Begin database transaction: lock account rows"]
    V -->|Invalid| R["REJECTED: attempt booked record"]
    TX --> OP["Check active status and balance; apply monetary operation"]
    OP --> AUD["Insert SUCCESS booking and audit"]
    AUD --> COM[Commit]
    COM --> S[Return SUCCESS]
    TX -->|Exception| RB[Rollback]
    OP -->|Exception| RB
    AUD -->|Exception| RB
    COM -->|Exception| RB
    RB --> CLASS{Failure category}
    CLASS -->|Duplicate key| DUP
    CLASS -->|Retryable lock conflict and attempts remain| TX
    CLASS -->|Business error| R
    CLASS -->|Other error or retries exhausted| F["FAILED: record separately"]
    R --> REC["FailureRecorder: booking + failure details + audit"]
    F --> REC
    REC -->|Cannot store booked form| M
    REC -->|Duplicate key| DUP
    REC -->|Stored| OUT[Return outcome]
    M -->|Stored| OUT
    M -->|Storage fails| MF["Log and return FAILED"]
```

The `TransactionService` is an orchestration layer without an outer monetary transaction. The `TransactionExecutor.execute()` and `FailureRecorder` methods run through separate Spring beans with transactional boundaries. An exception in the executor rolls back its balance and booking/audit changes before the service records a failure or attempts a retry. Complete database unavailability can prevent durable failure recording. The duplicate lookup occurs before the main outcome-handling try block, so a lookup exception may propagate instead of returning a transaction result.

## Concurrency boundary

`SimulationRunner` uses a fixed-size `ExecutorService` and a semaphore that caps outstanding submitted work, not just running threads. Each task invokes the shared service, releases its permit in a `finally` block and updates thread-safe outcome counters. This bounded simulation path is distinct from normal HTTP request execution. In both paths, InnoDB row locks and transaction boundaries protect account balances across threads.

See [design note](design-note.md) and [ER diagram](er-diagram.md).
