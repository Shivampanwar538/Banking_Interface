package com.shivam.bankinginterface.repository;

import com.shivam.bankinginterface.model.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;


/** Checks report totals, account filters and branch visibility against the database. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ReportRepositoryTest {
    @Autowired ReportRepository reports;
    @Autowired BankTransactionRepository transactions;
    @Autowired FailedTransactionRepository failures;
    @Autowired RejectedRequestRepository rejected;
    @Autowired JdbcTemplate jdbc;

    /** Inserts a transaction with the details needed for a report test. */
    private void book(String id, String type, String src, String dst, String amount, String status) {
        transactions.insert(new BankTransaction(id, type, "ATM", src, dst, new BigDecimal(amount), status));
    }


    /** Checks that page totals and rows count only the selected account's activity. */
    @Test
    void accountHistoryListsOnlyThatAccountInPages() {
        book("RPT-1", "DEPOSIT", null, "RPT-ACC", "10", "SUCCESS");
        book("RPT-2", "WITHDRAWAL", "RPT-ACC", null, "5", "SUCCESS");
        book("RPT-3", "DEPOSIT", null, "RPT-ACC", "7", "SUCCESS");
        book("RPT-4", "DEPOSIT", null, "OTHER-ACC", "7", "SUCCESS");

        PageResult first = reports.accountHistory("RPT-ACC", 0, 2);
        PageResult second = reports.accountHistory("RPT-ACC", 1, 2);

        assertEquals(3L, first.total());
        assertEquals(2, first.rows().size());
        assertEquals(1, second.rows().size());
    }

    /** Checks that a withdrawal appears in the account owner's history. */
    @Test
    void customerHistoryIncludesTheirAccountsTransactions() {
        book("RPT-C1", "WITHDRAWAL", "ACC1000002", null, "5", "SUCCESS");

        PageResult page = reports.customerHistory(2, null ,0, 100);

        assertTrue(page.rows().stream().anyMatch(r -> r.get("transaction_id").equals("RPT-C1")));
    }

    /** Checks that the report includes accounts above the transaction count limit. */
    @Test
    void busyAccountsListsAccountsOverTheLimit() {
        book("RPT-B1", "DEPOSIT", null, "RPT-BUSY", "1", "SUCCESS");
        book("RPT-B2", "DEPOSIT", null, "RPT-BUSY", "1", "SUCCESS");
        book("RPT-B3", "DEPOSIT", null, "RPT-BUSY", "1", "SUCCESS");
        book("RPT-Q1", "DEPOSIT", null, "RPT-QUIET", "1", "SUCCESS");

        List<Map<String, Object>> rows = reports.busyAccounts(2, null);

        assertTrue(rows.stream().anyMatch(r -> r.get("account_number").equals("RPT-BUSY")));
        assertTrue(rows.stream().noneMatch(r -> r.get("account_number").equals("RPT-QUIET")));
    }

    /** Checks the ten-account limit and the branch filter. */
    @Test
    void topAccountsAreLimitedAndScopedToTheBranch() {
        book("RPT-T1", "DEPOSIT", null, "ACC1000001", "10", "SUCCESS");
        book("RPT-T2", "DEPOSIT", null, "ACC1000002", "10", "SUCCESS");

        List<Map<String, Object>> branch1 = reports.topAccounts(1L);

        assertTrue(reports.topAccounts(null).size() <= 10);
        assertTrue(branch1.stream().anyMatch(r -> r.get("account_number").equals("ACC1000001")));
        assertTrue(branch1.stream().noneMatch(r -> r.get("account_number").equals("ACC1000002")));
    }

    /** Checks that the report includes stored failures and malformed requests. */
    @Test
    void failuresByReasonCountsBothTables() {
        book("RPT-F1", "WITHDRAWAL", "ACC1000001", null, "99999", "REJECTED");
        failures.insert(new FailedTransaction("RPT-F1", "INSUFFICIENT_BALANCE", "RPT failed reason"));
        rejected.insert(new RejectedRequest("rpt-ref", "RPT-F2", "REFUND", "ATM", null, "ACC1000001", "10",
                "VALIDATION", "RPT malformed reason"));

        List<Map<String, Object>> rows = reports.failuresByReason(null);

        assertTrue(rows.stream().anyMatch(r -> r.get("reason").equals("RPT failed reason")));
        assertTrue(rows.stream().anyMatch(r -> r.get("reason").equals("RPT malformed reason")));
    }

    /** Checks that today's deposit contributes to today's total. */
    @Test
    void dailyAmountIncludesTodaysDeposit() {
        book("RPT-D1", "DEPOSIT", null, "RPT-DAY", "100.50", "SUCCESS");
        String today = jdbc.queryForObject("select date_format(now(), '%Y-%m-%d')", String.class);

        BigDecimal total = reports.dailyAmountByType(null).stream()
                .filter(r -> r.get("day").equals(today) && r.get("type").equals("DEPOSIT"))
                .map(r -> (BigDecimal) r.get("total_amount")).findFirst().orElseThrow();

        assertTrue(total.compareTo(new BigDecimal("100.50")) >= 0);
    }

    /** Compares the dashboard's account count with the branch's stored count. */
    @Test
    void dashboardIsScopedToTheBranch() {
        long branch1Accounts = jdbc.queryForObject("select count(*) from account where branch_id = 1", Long.class);

        Map<String, Object> branch = reports.dashboard(1L);
        Map<String, Object> all = reports.dashboard(null);

        assertEquals(branch1Accounts, ((Number) branch.get("accounts")).longValue());
        assertTrue(((Number) all.get("accounts")).longValue() >= branch1Accounts);
        assertNotNull(branch.get("daily"));
    }

    /** Checks the number of accounts returned for one customer. */
    @Test
    void accountListFiltersByCustomer() {
        long expected = jdbc.queryForObject("select count(*) from account where customer_id = 2", Long.class);

        PageResult page = reports.accounts(null, 2L, "", 0, 20);

        assertEquals(expected, page.total());
        assertEquals((int) expected, page.rows().size());
    }
    /** Checks that the audit page excludes another branch's entries. */
    @Test
    void auditHistoryRespectsBranchScope() {
        book("RPT-A1", "DEPOSIT", null,
                "ACC1000001", "10", "SUCCESS");

        book("RPT-A2", "DEPOSIT", null,
                "ACC1000002", "10", "SUCCESS");

        jdbc.update("""
            insert into transaction_audit
                (transaction_id, outcome, thread_name, duration_ms)
            values (?, 'SUCCESS', 'test', 10)
            """, "RPT-A1");

        jdbc.update("""
            insert into transaction_audit
                (transaction_id, outcome, thread_name, duration_ms)
            values (?, 'SUCCESS', 'test', 10)
            """, "RPT-A2");

        var rows = reports.auditHistory(1L, 0, 100).rows();

        assertTrue(rows.stream().anyMatch(
                r -> "RPT-A1".equals(r.get("transaction_id"))));

        assertFalse(rows.stream().anyMatch(
                r -> "RPT-A2".equals(r.get("transaction_id"))));
    }
}