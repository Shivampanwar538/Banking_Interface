package com.shivam.bankinginterface.simulation;

import com.shivam.bankinginterface.model.TransactionRequest;
import com.shivam.bankinginterface.service.TransactionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Measures throughput and checks balances across different worker counts. */
@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.datasource.hikari.maximum-pool-size=25",
        "logging.level.com.shivam.bankinginterface=WARN",})
@EnabledIfSystemProperty(named = "benchmark", matches = "true")
@Timeout(value = 45, unit = TimeUnit.MINUTES)
class BenchmarkTest {
    private static final int TOTAL = Integer.getInteger("benchmark.total", 50_000);
    private static final int ACCOUNT_COUNT = Integer.getInteger("benchmark.accounts", 200);
    private static final int QUEUE_LIMIT = Integer.getInteger("benchmark.queue", 1000);
    private static final long SEED = Long.getLong("benchmark.seed", 42L);
    private static final int[] WORKERS = Arrays.stream(System.getProperty("benchmark.workers", "1,5,10,20").split(","))
            .map(String::trim).mapToInt(Integer::parseInt).toArray();
    private static final BigDecimal START_BALANCE = new BigDecimal("1000000.00");

    private static final Logger log = LoggerFactory.getLogger(BenchmarkTest.class);

    @Autowired SimulationRunner runner;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionService service;

    private List<String> accounts;

    /** Replaces old benchmark data with funded accounts for this run. */
    @BeforeEach
    void createAccounts() {
        removeAll();
        accounts = IntStream.rangeClosed(1, ACCOUNT_COUNT).mapToObj(i -> String.format("BNC%06d", i)).toList();
        for (String number : accounts) {
            jdbc.update("insert into account (customer_id, branch_id, account_number, balance, status) "
                    + "values (1, 1, ?, ?, 'ACTIVE')", number, START_BALANCE);
        }
    }

    /** Removes benchmark data unless the run was configured to keep it. */
    @AfterEach
    void cleanup() {
        if (!Boolean.getBoolean("benchmark.keep")) {
            removeAll();
        }
    }

    /** Deletes simulation records and benchmark accounts. */
    void removeAll() {
        cleanRows();
        jdbc.update("delete from account where account_number like 'BNC%'");
    }

    /** Deletes simulation requests, transactions, failures and audit entries. */
    private void cleanRows() {
        jdbc.update("delete from transaction_audit where transaction_id like 'SIM%'");
        jdbc.update("delete from failed_transaction where transaction_id like 'SIM%'");
        jdbc.update("delete from bank_transaction where transaction_id like 'SIM%'");
        jdbc.update("delete from rejected_request where transaction_id like 'SIM%'");
    }

    /** Restores starting balances and clears simulation records before comparing worker counts. */
    private void resetRun() {
        cleanRows();
        jdbc.update("update account set balance = ? where account_number like 'BNC%'", START_BALANCE);
        assertEquals(0, jdbc.queryForObject(
                "select count(*) from bank_transaction where transaction_id like 'SIM%'", Integer.class));
        assertEquals(0, totalBalance().compareTo(START_BALANCE.multiply(BigDecimal.valueOf(ACCOUNT_COUNT))),
                "reset left the balances wrong");
    }

    /** Sums the balances across benchmark accounts. */
    private BigDecimal totalBalance() {
        return jdbc.queryForObject("select sum(balance) from account where account_number like 'BNC%'", BigDecimal.class);
    }

    /** Sums successful simulation amounts for one transaction type. */
    private BigDecimal successfulTotal(String type) {
        return jdbc.queryForObject("select coalesce(sum(amount), 0) from bank_transaction "
                + "where transaction_id like 'SIM%' and status = 'SUCCESS' and type = ?", BigDecimal.class, type);
    }

    /** Checks outcome counts, nonnegative balances and the expected total balance. */
    private void verify(RunResult r, int total) {
        String run = r.workers() + " workers";
        assertEquals(total, r.success() + r.rejected() + r.failed() + r.duplicate(), run + ": every request needs one outcome");
        assertEquals(0, r.failed(), run + ": no request may fail");
        assertEquals(total / 100, r.duplicate(), run + ": planned duplicates");
        assertEquals(0, jdbc.queryForObject("select count(*) from account where balance < 0", Integer.class),
                run + ": negative balance");
        BigDecimal expected = START_BALANCE.multiply(BigDecimal.valueOf(ACCOUNT_COUNT))
                .add(successfulTotal("DEPOSIT")).subtract(successfulTotal("WITHDRAWAL"));
        assertEquals(0, totalBalance().compareTo(expected), run + ": money not conserved");
    }

    /** Reads MySQL's global row-lock counters. */
    private Map<String, Long> rowLockStats() {
        Map<String, Long> stats = new HashMap<>();
        for (Map<String, Object> row : jdbc.queryForList("show global status like 'Innodb_row_lock%'")) {
            stats.put((String) row.get("Variable_name"), Long.parseLong((String) row.get("Value")));
        }
        return stats;
    }

    /** Calculates how much one counter changed during a run. */
    private long delta(Map<String, Long> before, Map<String, Long> after, String key) {
        return after.getOrDefault(key, 0L) - before.getOrDefault(key, 0L);
    }

    /** Appends the environment and measured results to the benchmark report. */
    private void writeResults(List<String> rows) throws IOException {
        String version = jdbc.queryForObject("select version()", String.class);
        String environment = "- Date: " + LocalDateTime.now() + "\n"
                + "- Java: " + System.getProperty("java.version") + ", OS: " + System.getProperty("os.name")
                + ", CPU cores: " + Runtime.getRuntime().availableProcessors() + "\n"
                + "- MySQL: " + version + "\n"
                + "- Workload: " + TOTAL + " requests, seed " + SEED + ", " + ACCOUNT_COUNT + " accounts, queue limit "
                + QUEUE_LIMIT + ", connection pool 25, log level WARN\n";
        String header = "| Workers | Total ms | Success | Rejected | Failed | Duplicate | TPS | Row-lock waits | Row-lock wait ms | Retries | Successful Retries |\n" + "|---|---|---|---|---|---|---|---|---|---|---|\n";
        Files.writeString(Path.of("docs/benchmark-results.md"),
                "# Benchmark results\n\n" + environment + "\n" + header + String.join("\n", rows) + "\n",
                StandardOpenOption.CREATE,
                StandardOpenOption.APPEND);
    }

    /** Runs a warm-up, then compares worker counts using the same workload. */
    @Test
    void engineStaysCorrectAndWeMeasureThroughput() throws Exception {
        resetRun();
        log.warn("Warm-up started | Workers=5");
        RunResult trial = runner.run(new WorkloadGenerator().generate(500, SEED, accounts), 5, 100);
        verify(trial, 500);

        List<TransactionRequest> workload = new WorkloadGenerator().generate(TOTAL, SEED, accounts);
        List<String> rows = new ArrayList<>();
        try {
            for (int workers : WORKERS) {
                resetRun();
                Map<String, Long> before = rowLockStats();
                log.warn("Benchmark started | Workers={} | Transactions={}", workers, TOTAL);
                int retriesBefore = service.getRetries();
                int successfulBefore = service.getSuccessfulRetries();
                RunResult r = runner.run(workload, workers, QUEUE_LIMIT);
                Map<String, Long> after = rowLockStats();
                rows.add(String.format("| %d | %d | %d | %d | %d | %d | %.0f | %d | %d |%d | %d |",
                        r.workers(), r.millis(), r.success(), r.rejected(), r.failed(), r.duplicate(), r.tps(),
                        delta(before, after, "Innodb_row_lock_waits"), delta(before, after, "Innodb_row_lock_time"),service.getRetries() - retriesBefore,
                        service.getSuccessfulRetries() - successfulBefore));
                verify(r, TOTAL);
            }
        } finally {
            writeResults(rows);
        }
    }
}