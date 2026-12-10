package com.shivam.bankinginterface.simulation;

import com.shivam.bankinginterface.model.TransactionRequest;
import com.shivam.bankinginterface.model.TransactionResult;
import com.shivam.bankinginterface.service.TransactionService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static java.util.Objects.requireNonNull;

/** One-time seed for the local demonstration database only. Not a benchmark. */
@SpringBootTest
@ActiveProfiles("test")
@EnabledIfSystemProperty(named = "demo.seed", matches = "true")
class DemoDataSeedTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionService service;
    @Autowired PlatformTransactionManager transactionManager;

    private final Random random = new Random(20261203L);
    private final List<String> demoAccounts = new ArrayList<>();
    private int sequence;
    private int success;
    private int rejected;
    private int failed;

    private static final String[][] NAMES = {
            {"Aarav", "Sharma"}, {"Meera", "Kapoor"}, {"Kabir", "Malhotra"},
            {"Ananya", "Mehta"}, {"Ishaan", "Khanna"}, {"Naina", "Verma"},
            {"Rohan", "Sethi"}, {"Kavya", "Arora"}, {"Arjun", "Gupta"},
            {"Diya", "Bansal"}, {"Aditya", "Chopra"}, {"Sana", "Kaur"},
            {"Vikram", "Joshi"}, {"Neha", "Goyal"}, {"Dev", "Saxena"},
            {"Riya", "Singhal"}, {"Karan", "Anand"}, {"Tara", "Sood"}
    };

    /** Replaces isolated benchmark data with demo customers and a month of account activity. */
    @Test
    void replaceBenchmarkWithDemoData() {
        check("bankinginterface".equals(jdbc.queryForObject("select database()", String.class)),
                "Wrong database: this seed is for local bankinginterface only");
        check(Boolean.getBoolean("demo.confirm"), "Backup the demo database, then set -Ddemo.confirm=true");

        List<Long> branches = jdbc.queryForList("select branch_id from branch order by branch_id", Long.class);
        check(branches.size() >= 2, "At least two branches are required");

        // Refuse accidental reruns, including a partially completed earlier run.
        check(count("select count(*) from customer where email like 'bms-demo-%@example.invalid'") == 0
                        && count("select count(*) from bank_transaction where transaction_id like 'DEMO-SEED-%'") == 0
                        && count("select count(*) from rejected_request where transaction_id like 'DEMO-SEED-%'") == 0,
                "Demo data already exists. Do not rerun; restore backup if an earlier run was interrupted");

        LocalDateTime anchor = requireNonNull(jdbc.queryForObject("select current_timestamp", LocalDateTime.class));
        TransactionTemplate tx = new TransactionTemplate(transactionManager);

        // Cleanup and new master data are atomic; never touch ordinary transaction rows.
        tx.executeWithoutResult(status -> {
            verifyBenchmarkIsIsolated();
            jdbc.update("delete from transaction_audit where transaction_id like 'SIM%'");
            jdbc.update("delete from failed_transaction where transaction_id like 'SIM%'");
            jdbc.update("delete from rejected_request where transaction_id like 'SIM%'");
            jdbc.update("delete from bank_transaction where transaction_id like 'SIM%'");
            jdbc.update("delete from account where account_number like 'BNC%'");
            createDemoAccounts(branches, anchor.minusDays(31));
        });

        LocalDateTime firstDay = anchor.minusDays(30);
        for (String account : demoAccounts) {
            submit(tx, "DEPOSIT", "BRANCH", null, account,
                    BigDecimal.valueOf(15000 + random.nextInt(85001)), firstDay.minusMinutes(1));
        }

        for (int day = 0; day < 30; day++) {
            int dailyCount = 55 + random.nextInt(16);
            int[] seconds = random.ints(dailyCount, 0, 86400).sorted().toArray();
            LocalDateTime date = firstDay.plusDays(day);
            for (int second : seconds) {
                String account = pickAccount();
                int roll = random.nextInt(100);
                LocalDateTime when = date.plusSeconds(second);
                if (roll < 43) {
                    submit(tx, "DEPOSIT", pick("BRANCH", "MOBILE", "INTERNET", "ATM"), null, account,
                            amount(300, 18000), when);
                } else if (roll < 73) {
                    submit(tx, "WITHDRAWAL", pick("ATM", "BRANCH", "MOBILE"), account, null,
                            amount(100, 4500), when);
                } else {
                    String destination;
                    do { destination = pickAccount(); } while (account.equals(destination));
                    submit(tx, "TRANSFER", pick("UPI", "MOBILE", "INTERNET", "BRANCH"), account, destination,
                            amount(50, 7500), when);
                }
            }
            if (day % 5 == 0) {
                // Real business-rule failures, recorded by the existing service.
                submit(tx, "WITHDRAWAL", "ATM", pickAccount(), null,
                        new BigDecimal("10000000.00"), date.plusSeconds(86398));
                submit(tx, "DEPOSIT", "MOBILE", null, pickAccount(),
                        new BigDecimal("-50.00"), date.plusSeconds(86399));
            }
        }

        // Give the original seeded customer logins some recent history too.
        List<String> existing = jdbc.queryForList("""
                select account_number from account
                where status = 'ACTIVE' and account_number in (
                    'ACC1000001','ACC1000002','ACC1000003','ACC1000004',
                    'ACC1000005','ACC1000006','ACC1000007','ACC1000008',
                    'ACC1000009','ACC1000010','ACC1000011','ACC2000014')
                order by account_number
                """, String.class);
        for (String account : existing) {
            submit(tx, "DEPOSIT", "BRANCH", null, account, amount(2000, 6000), null);
            submit(tx, "WITHDRAWAL", "ATM", account, null, amount(100, 1200), null);
        }

        check(count("select count(*) from account where account_number like 'BNC%'") == 0,
                "Benchmark accounts remain");
        check(count("select count(*) from bank_transaction where transaction_id like 'SIM%'") == 0,
                "Benchmark transactions remain");
        check(count("""
                select count(*) from account a join customer c on c.customer_id = a.customer_id
                where c.email like 'bms-demo-%@example.invalid' and a.balance < 0
                """) == 0, "Negative demo balance");
        check(success + rejected + failed == sequence, "Outcome count mismatch");
        System.out.printf("Demo accounts=%d, requests=%d, success=%d, rejected=%d, failed=%d%n",
                demoAccounts.size(), sequence, success, rejected, failed);
    }

    /** Stops cleanup if benchmark records and ordinary accounts are linked. */
    private void verifyBenchmarkIsIsolated() {
        check(count("""
                select count(*) from account
                where account_number like 'BNC%'
                  and (customer_id <> 1 or branch_id <> 1)
                """) == 0, "Unexpected benchmark account ownership. Cleanup aborted");
        // Refuse deletion if a manual transaction references a benchmark account,
        // or a benchmark transaction references any ordinary account.
        check(count("""
                select count(*) from bank_transaction
                where (transaction_id not like 'SIM%' and
                    (source_account like 'BNC%' or destination_account like 'BNC%'))
                   or (transaction_id like 'SIM%' and (
                    (source_account is not null and source_account not like 'BNC%') or
                    (destination_account is not null and destination_account not like 'BNC%')))
                """) == 0, "Benchmark and ordinary transaction data are mixed. Cleanup aborted");
        check(count("""
                select count(*) from rejected_request
                where ((transaction_id is null or transaction_id not like 'SIM%') and
                    (source_account like 'BNC%' or destination_account like 'BNC%'))
                   or (transaction_id like 'SIM%' and (
                    (source_account is not null and source_account not like 'BNC%') or
                    (destination_account is not null and destination_account not like 'BNC%')))
                """) == 0, "Rejected requests mix demo and ordinary accounts. Cleanup aborted");
    }

    /** Creates fictional customers and distributes their accounts across branches. */
    private void createDemoAccounts(List<Long> branches, LocalDateTime created) {
        for (int i = 0; i < NAMES.length; i++) {
            String[] name = NAMES[i];
            GeneratedKeyHolder key = new GeneratedKeyHolder();
            final int n = i + 1;
            jdbc.update(connection -> {
                PreparedStatement ps = connection.prepareStatement("""
                        insert into customer (first_name, last_name, email, phone_number,
                            date_of_birth, address, created_at)
                        values (?, ?, ?, ?, ?, ?, ?)
                        """, Statement.RETURN_GENERATED_KEYS);
                ps.setString(1, name[0]);
                ps.setString(2, name[1]);
                ps.setString(3, "bms-demo-%02d@example.invalid".formatted(n));
                ps.setString(4, "%010d".formatted(n)); // Fictional, non-contactable seed numbers.
                ps.setObject(5, LocalDate.of(1982 + n, 1 + n % 12, 1 + n % 25));
                ps.setString(6, "Demo residence " + n);
                ps.setTimestamp(7, Timestamp.valueOf(created));
                return ps;
            }, key);
            long customerId = requireNonNull(key.getKey()).longValue();
            createAccount(customerId, branches.get(i % branches.size()), created);
            if (i < 6) {
                createAccount(customerId, branches.get((i + 1) % branches.size()), created);
            }
        }
    }

    /** Opens a zero-balance demo account and assigns its permanent number. */
    private void createAccount(long customerId, long branchId, LocalDateTime created) {
        String placeholder = "TMP-DEMO-%02d".formatted(demoAccounts.size());
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement("""
                    insert into account (customer_id, branch_id, account_number, balance, status, created_at)
                    values (?, ?, ?, 0.00, 'ACTIVE', ?)
                    """, Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, customerId);
            ps.setLong(2, branchId);
            ps.setString(3, placeholder);
            ps.setTimestamp(4, Timestamp.valueOf(created));
            return ps;
        }, key);
        long id = requireNonNull(key.getKey()).longValue();
        String number = "ACC%07d".formatted(id);
        check(jdbc.update("update account set account_number = ? where account_id = ?", number, id) == 1,
                "Could not finalize account number");
        demoAccounts.add(number);
    }

    /** Processes a demo request, checks its stored outcome and sets its activity time. */
    private void submit(TransactionTemplate tx, String type, String channel, String source,
                        String destination, BigDecimal amount, LocalDateTime when) {
        String id = "DEMO-SEED-%06d".formatted(++sequence);
        TransactionResult result = service.process(new TransactionRequest(id, source, destination, amount, type, channel));
        switch (result.status()) {
            case "SUCCESS" -> success++;
            case "REJECTED" -> rejected++;
            case "FAILED" -> failed++;
            default -> throw new IllegalStateException("Unexpected seed outcome: " + result);
        }
        tx.executeWithoutResult(status -> {
            long booked = count("select count(*) from bank_transaction where transaction_id = ?", id);
            long malformed = count("select count(*) from rejected_request where transaction_id = ?", id);
            check(booked + malformed == 1, "Missing or ambiguous stored outcome: " + id);
            if (booked == 1) {
                check(count("select count(*) from transaction_audit where transaction_id = ?", id) > 0,
                        "Missing transaction audit: " + id);
            } else {
                check(!"SUCCESS".equals(result.status()), "Successful outcome lacks booking: " + id);
            }
            if (when != null) {
                Timestamp time = Timestamp.valueOf(when);
                jdbc.update("update bank_transaction set created_at = ? where transaction_id = ?", time, id);
                jdbc.update("update transaction_audit set created_at = ? where transaction_id = ?", time, id);
                jdbc.update("update failed_transaction set created_at = ? where transaction_id = ?", time, id);
                jdbc.update("update rejected_request set created_at = ? where transaction_id = ?", time, id);
            }
        });
    }

    /** Picks a demo account, giving the first half of the list slightly more activity. */
    private String pickAccount() {
        // Mild activity variation, without the benchmark's concentrated hot-account bias.
        int bound = random.nextInt(4) == 0 ? demoAccounts.size() / 2 : demoAccounts.size();
        return demoAccounts.get(random.nextInt(bound));
    }

    /** Picks a random amount within the supplied range, down to the cent. */
    private BigDecimal amount(int min, int max) {
        long cents = min * 100L + random.nextInt((max - min) * 100 + 1);
        return BigDecimal.valueOf(cents, 2);
    }

    /** Chooses one of the supplied values at random. */
    private String pick(String... values) {
        return values[random.nextInt(values.length)];
    }

    /** Returns the database count used by a demo data check. */
    private long count(String sql, Object... args) {
        return requireNonNull(jdbc.queryForObject(sql, Long.class, args));
    }

    /** Stops the demo setup when a required condition fails. */
    private static void check(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }
}
