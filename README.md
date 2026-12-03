# Multi-Threaded Banking Transaction Processing System

A Java-based miniature banking system designed for concurrent, reliable and auditable transaction processing. It supports concurrent transaction processing, database-backed balances, idempotency, structured logs, audit trails and role-based banking reports.

## Features

- Deposit, withdrawal and account-to-account transfer through ATM, Internet, Mobile, Branch and simulated UPI channels.
- Account validation, active-status checks, sufficient-balance checks, duplicate detection and transactional rollback.
- Pessimistic row locking, deterministic transfer lock order and bounded retry for lock conflicts.
- Session-based authentication, BCrypt password hashes, CSRF protection and role/ownership checks.
- Administrator reports, branch-manager operations, customer dashboards, transaction history and staff audit reports.
- Manager-assisted walk-in customer registration and additional account creation; read-only role-specific profiles and staff-visible customer IDs.
- Repeatable 50,000-request benchmark at 1, 5, 10 and 20 worker threads.

## Technology stack

| Layer | Technology |
|---|---|
| Backend | Java 17+, Spring Boot 4.2.0 (as declared in `pom.xml`) |
| Persistence | MySQL 8, InnoDB, JdbcTemplate / NamedParameterJdbcTemplate, HikariCP |
| Security | Spring Security, HTTP sessions, BCrypt, CSRF |
| Frontend | HTML, CSS, vanilla JavaScript, Chart.js 4.4.7 via CDN |
| Build and tests | Maven Wrapper, JUnit 5, Mockito, Spring Boot integration tests |
| Logging | SLF4J and Logback |

## Setup

### 1. Prerequisites

Install a patched JDK 17 or compatible later JDK, MySQL 8.0.16+ (enforced CHECK constraints), and Git. MySQL must be running locally on port 3306. Internet access is needed for initial Maven dependency downloads and the Chart.js CDN. MySQL Workbench is optional.

```powershell
git clone https://github.com/Shivampanwar538/Banking_Interface.git
cd Banking_Interface
java -version
.\mvnw.cmd -version
```

### 2. Initialize two separate databases

In MySQL Workbench, execute:

```sql
create database BankingInterface;
create database bankinginterface_test;
```

For **each fresh database**, select it with `USE BankingInterface;` or `USE bankinginterface_test;` and execute the following files from `src/main/resources/db/sql_queries`, in this exact order:

1. `v1_initial_tables_created.sql`
2. `v2_sample_data.sql`
3. `v3_rejected_requests_table.sql`
4. `v4_report_indexes.sql`
5. `v5_app_user.sql`

The scripts are executed manually, not by an automatic migration tool. Do not rerun them against a populated database. Match the exact database-name casing on case-sensitive systems (the main configuration uses `BankingInterface`). The test database must retain its original fixture IDs and contain no ordinary customer logins. Both schemas should contain eight tables; the initial seed has three branches, five customers and fifteen accounts. `reports.sql` contains reporting queries; it is not a migration.

### 3. Configure environment variables

In the PowerShell terminal used to start Maven:

```powershell
$env:DB_PASSWORD = Read-Host 'Local MySQL password'
$env:DEMO_PASSWORD = Read-Host 'Choose a private demo login password'
```

The default MySQL username is `root` for local development. To use a different local account, set `SPRING_DATASOURCE_USERNAME` and grant it privileges on the two schemas. Use private environment variables, never committed secrets. The demo password is required only when `app_user` is empty. On macOS/Linux use `export` for environment variables and `./mvnw` instead of `./mvnw.cmd`.

### 4. Start the application

```powershell
.\mvnw.cmd spring-boot:run
```

Open <http://localhost:8080/>. Health check: <http://localhost:8001/actuator/health> (local only). On initial startup `DemoUsers` creates the following users with the configured demo password:

| Username | Role | Scope |
|---|---|---|
| `admin` | ADMIN | Bank-wide reports and administration |
| `manager1` | BRANCH_MANAGER | Branch ID 1 |
| `customer` | CUSTOMER | Customer ID 2 |

If the users already exist, changing `DEMO_PASSWORD` does not reset their passwords. Newly created manager and walk-in customer accounts receive temporary passwords and must change them before accessing banking APIs. Demo credentials are for local assessment only.

## Demonstration

1. Log in as `customer`. View accounts; submit a small deposit, withdrawal and transfer. Customer 2 owns `ACC1000002`, `ACC1000007` and `ACC2000014` in the original seed. Transfer to another valid active account, e.g. `ACC1000003`. Verify transaction history and balances.
2. Log out and sign in as `manager1`. View branch-scoped reports, account status operations and walk-in account opening. Manager transactions are scoped to the source account (destination for a deposit).
3. Log in as `admin`. Inspect reports, history, audit, branches and staff. Admin monetary submissions are forbidden by the backend (HTTP 403). The Transactions navigation item and page are restricted to managers and customers.
4. Successful login opens the authenticated homepage; select Open dashboard. Click your username to open My Profile (`/profile`), which retrieves only the signed-in user’s permitted details via `/api/me/profile`.
5. Use History to retrieve complete customer history across pages, or individual account history. Aggregate reports and audit records are restricted to staff.
6. Run the concurrency, duplicate and rollback tests below, then review benchmark and query analysis documents.

### Optional: realistic dashboard data

The original seed has balances but no transaction history. For a richer local demonstration, the existing opt-in `DemoDataSeedTest` replaces isolated `SIM%` / `BNC%` benchmark records with fictional customers and varied history using the transaction service. **Back up the main database and stop the application first.** This is a one-time operation, not part of the normal test suite. The helper requires the database name returned by `SELECT DATABASE()` to be exactly `bankinginterface` (the supplied Windows environment is case-insensitive); do not bypass the check on other systems. It also refuses mixed benchmark/ordinary records and accidental reruns. The seed modifies original active account balances by posting new transactions. It does not create logins for fictional customers.

```powershell
.\mvnw.cmd test "-Dtest=DemoDataSeedTest" "-Ddemo.seed=true" "-Ddemo.confirm=true" "-Dspring.datasource.url=jdbc:mysql://localhost:3306/bankinginterface" "-Dspring.sql.init.mode=never"
```

If the seed fails partway through, restore the backup instead of forcing a rerun. Never use the main-database override for ordinary tests or benchmarks.

### Optional: provision demo logins

After the first application startup (which initializes the three default users), stop the app and back up the main demo database. Run only on your local disposable demonstration database:

```powershell
.\mvnw.cmd test "-Dtest=DemoLoginSeedTest" "-Ddemo.logins=true" "-Dspring.datasource.url=jdbc:mysql://localhost:3306/bankinginterface" "-Dspring.sql.init.mode=never"
```

This opt-in utility creates missing customer logins using registered emails, renames numbered manager usernames to city-based names (with collision suffixes where necessary), and creates missing branch managers. Existing passwords and IDs are retained; new users must change generated temporary passwords. On the original three-branch seed, the manager names are `manager.chandigarh`, `manager.mohali`, `manager.panchkula`; the original customer login becomes `amit@example.com`. Existing passwords cannot be recovered. With the 18 added demo customers, the expected total is 23 customer logins, three managers and one admin (if no other users exist).

The utility writes `bms-demo-logins.tsv` in the current OS user's home directory, outside the repository. It refuses to overwrite an existing export. Check Maven success before using the file; an export can exist even if a subsequent database commit fails. Store privately, never commit or share passwords, and remove the export when no longer needed. Do not run it against ordinary tests or production data. The default users listed above apply to fresh startup **before** running this utility.

## Automated tests

Stop the running application if its management port conflicts with tests. Use a freshly seeded **test** database. Ensure no environment variable overrides the datasource URL to the main database. `application-test.properties` points to `bankinginterface_test` and `DemoUsers` is disabled in the `test` profile.

```powershell
.\mvnw.cmd test
.\mvnw.cmd test "-Dtest=ConcurrencyTest,TransferRollbackTest,TransactionServiceTest"
.\mvnw.cmd test "-Dtest=AccessGuardTest,TransactionControllerTest,AuthHttpTest,OnboardingServiceTest,ReportRepositoryTest"
```

`ConcurrencyTest.onlyOneOfTwoCompetingWithdrawalsSucceeds` repeats the ₹10,000 / ₹7,000 / ₹5,000 scenario 100 times; expected balance is ₹3,000 or ₹5,000, with exactly one success. Other tests cover concurrent duplicate IDs, opposite-direction transfers, rollback after a debit, validation, retries, reporting scopes, authentication and CSRF. Inspect `target/surefire-reports` for actual results. Benchmark and both demo seed tests are skipped by default. See the [mandatory test map](docs/test-guide.md) for exact test methods and expected assertions.

## Performance testing

Run on the isolated test schema only. The benchmark resets its synthetic records before each worker-count run, warms up with 500 requests and uses the same seeded 50,000-request workload for each comparison. It creates 200 synthetic accounts and includes intentional invalid and duplicate requests.

```powershell
.\mvnw.cmd test "-Dtest=BenchmarkTest" "-Dbenchmark=true"
```

Default workers: `1,5,10,20`; queue limit: 1000; connection pool: 25; seed: 42. Overrides include `benchmark.total`, `benchmark.accounts`, `benchmark.queue`, `benchmark.seed`, `benchmark.workers`. Results append to `docs/benchmark-results.md`. Default cleanup removes benchmark records; `benchmark.keep=true` retains the last run for SQL investigation in the test schema. A subsequent benchmark run without the keep flag cleans synthetic records before and after its run. The recorded baseline is about 126 to 1,243 requests/second from 1 to 20 workers; these are historical measurements, not guaranteed throughput. See [performance analysis](docs/performance-analysis.md) and [raw benchmark results](docs/benchmark-results.md).

## Reports

All paths below are GET under `/api/reports/`.

| Report | Endpoint |
|---|---|
| Dashboard totals, type/outcome charts and 15-day deposit/withdrawal activity | `dashboard` |
| Top ten accounts by successful transaction volume | `top-accounts` |
| Failed and rejected requests grouped by reason | `failures-by-reason` |
| Daily successful transaction amount by type | `daily-amount` |
| Accounts with more than N successful transactions | `busy-accounts?min=100` |
| Complete booked history for a customer | `customer-history/{customerId}?page=0&size=20` |
| Booked history for one account | `account-history/{accountNumber}?page=0&size=20` |
| Processing audit entries | `audit?page=0&size=20` |

History and audit pages return up to 100 rows at a time. Managers are scoped to their branch; customers can see only their own customer/account histories. The aggregate volume counts each successful transfer on both account sides, while daily amounts count it once. Malformed requests that cannot fit the booked schema are stored separately and contribute to failure reports rather than booked history.

## Assumptions and scope

- All values are in INR, stored as `BigDecimal` / `DECIMAL(15,2)`; valid transaction amounts are positive, at most two decimal places and no greater than ₹1 crore.
- UPI is a simulated channel for transfers, not an external payment integration. There are no fees, interest, exchange rates, or external settlement.
- `SUCCESS`, `REJECTED` and `FAILED` are booked statuses. `DUPLICATE` is a returned/audited outcome, not a second booking.
- The same transaction ID is used for retries. Opening balances are seeded; deposits and withdrawals change total bank balances, while transfers conserve them.
- Manager-assisted operations are immediate; public signup, account applications and customer transaction approval are deferred.
- The browser is not a security boundary. Authentication, CSRF and role/ownership checks are enforced server-side.
- This is an educational local prototype, not a production banking platform. No guarantee of persistent audit records during a database outage (the initial duplicate lookup can also throw before the service outcome handler); no real payment network, KYC or regulatory compliance implementation.

## Documentation

| Document | Purpose |
|---|---|
| [Architecture diagram](docs/architecture.md) | Layers, simulation path and transaction lifecycle |
| [ER diagram](docs/er-diagram.md) | All eight tables and actual relationships |
| [Design note](docs/design-note.md) | Locking, transaction boundaries, idempotency and indexes |
| [Query analysis](docs/query-analysis.md) | Measured EXPLAIN ANALYZE observations |
| [Benchmark results](docs/benchmark-results.md) | Historical raw measurements |
| [Performance analysis](docs/performance-analysis.md) | Comparative results and bottlenecks |
| [Mandatory test map](docs/test-guide.md) | Company requirements mapped to actual tests and verification steps |
| [Structured log evidence](docs/sample-logs.md) | Log format and exact capture procedure |

Source code is in `src/main/java/com/shivam/bankinginterface`, UI in `src/main/resources/static`, SQL in `src/main/resources/db/sql_queries`, tests in `src/test/java/com/shivam/bankinginterface`.
