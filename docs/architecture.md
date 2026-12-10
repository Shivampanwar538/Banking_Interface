# Architecture

The Spring Boot application serves the static frontend and JSON REST APIs. The simulator bypasses HTTP and invokes the same transaction service, allowing the benchmark to measure the engine and database rather than browser/network overhead.

```mermaid
flowchart TD
    subgraph FE["1. Frontend — Presentation Layer"]
        UI["HTML / CSS / JavaScript / Chart.js"]
    end

    subgraph SEC["2. Security Layer"]
        SS["Spring Security"]
        AG["AccessGuard"]
        SS --> AG
    end

    subgraph CL["3. Controller Layer — REST APIs"]
        TC["TransactionController"]
        RC["ReportController"]
        AC["AccountController"]
        UC["AuthController / UserController"]
    end

    subgraph SL["4. Service Layer — Business Logic"]
        TS["TransactionService"]
        V["TransactionValidator"]
        EX["TransactionExecutor"]
        FR["FailureRecorder"]
        AS["AccountService"]
        OS["OnboardingService"]

        TS --> V
        TS --> EX
        TS --> FR
    end

    subgraph DL["5. Data Access Layer"]
        RP["ReportRepository"]
        PR["OnboardingRepository"]
        DAO["JdbcTemplate Repositories"]
    end

    subgraph DBL["6. Database Layer"]
        DB[("MySQL 8 / InnoDB")]
    end

    subgraph SIM["Simulation and Performance Testing"]
        WG["WorkloadGenerator"]
        SR["SimulationRunner"]
        WG --> SR
    end

    subgraph OBS["Logging and Test Evidence"]
        LOG["SLF4J / Logback"]
        E["JUnit Benchmark Results"]
    end

    UI --> SS
    SS --> TC & RC & AC & UC
    TC -. Authorization .-> AG
    TC --> TS
    RC --> RP
    AC --> AS & RP
    UC --> OS & PR & DAO

    SR --> TS

    TS & EX & FR & AS & OS --> DAO
    RP & PR & DAO --> DB

    TS -. Logging .-> LOG
    SR -. Performance metrics .-> E

    style FE fill:#DBEAFE,stroke:#2563EB,color:#172554
    style SEC fill:#FEE2E2,stroke:#DC2626,color:#450A0A
    style CL fill:#EDE9FE,stroke:#7C3AED,color:#2E1065
    style SL fill:#DCFCE7,stroke:#16A34A,color:#052E16
    style DL fill:#FEF3C7,stroke:#D97706,color:#451A03
    style DBL fill:#CFFAFE,stroke:#0891B2,color:#083344
    style SIM fill:#FFEDD5,stroke:#EA580C,color:#431407
    style OBS fill:#F1F5F9,stroke:#64748B,color:#0F172A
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
