
package com.shivam.bankinginterface.repository;

import com.shivam.bankinginterface.model.PageResult;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads account activity, audit entries and dashboard totals. */
@Repository
public class ReportRepository {

    private static final String VOLUME = """
            select x.account_number, count(*) as transactions, sum(x.amount) as total_amount from (
                select source_account as account_number, amount from bank_transaction
                    where status = 'SUCCESS' and source_account is not null
                union all
                select destination_account, amount from bank_transaction
                    where status = 'SUCCESS' and destination_account is not null
            ) x
            """;

    private static final String HISTORY_COLUMNS = """
            t.transaction_id,
            date_format(t.created_at, '%Y-%m-%d %H:%i:%s') as created_at,
            t.type, t.channel, t.source_account, t.destination_account,
            t.amount, t.status, f.reason
            """;

    private final NamedParameterJdbcTemplate jdbc;

    /** Uses named SQL parameters for report queries. */
    public ReportRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Matches transactions when either account belongs to the selected branch. */
    private static String scope(Long branchId, String alias) {
        if (branchId == null) {
            return "";
        }

        return """
                and (
                    %1$s.source_account in (
                        select account_number from account where branch_id = :branchId
                    )
                    or %1$s.destination_account in (
                        select account_number from account where branch_id = :branchId
                    )
                )
                """.formatted(alias);
    }

    /** Limits account rankings to the given branch when one is supplied. */
    private static String accountScope(Long branchId) {
        return branchId == null ? "" : """
                where x.account_number in (
                    select account_number from account where branch_id = :branchId
                )
                """;
    }

    /** Supplies the branch ID to queries that need a branch filter. */
    private static Map<String, Object> branchParams(Long branchId) {
        Map<String, Object> params = new HashMap<>();

        if (branchId != null) {
            params.put("branchId", branchId);
        }

        return params;
    }

    /** Ranks up to ten accounts by successful transaction count, then by total amount. */
    public List<Map<String, Object>> topAccounts(Long branchId) {
        String sql = """
                %s
                %s
                group by x.account_number
                order by transactions desc, total_amount desc
                limit 10
                """.formatted(VOLUME, accountScope(branchId));

        return jdbc.queryForList(sql, branchParams(branchId));
    }

    /** Lists accounts whose successful transaction count exceeds the given limit. */
    public List<Map<String, Object>> busyAccounts(int min, Long branchId) {
        Map<String, Object> params = branchParams(branchId);
        params.put("min", min);

        String sql = """
                %s
                %s
                group by x.account_number
                having count(*) > :min
                order by transactions desc
                """.formatted(VOLUME, accountScope(branchId));

        return jdbc.queryForList(sql, params);
    }

    /** Counts matching reasons across failed transactions and rejected requests. */
    public List<Map<String, Object>> failuresByReason(Long branchId) {
        String sql = """
                select y.error_category, y.reason, count(*) as occurrences
                from (
                    select f.error_category, f.reason
                    from failed_transaction f
                    join bank_transaction t on t.transaction_id = f.transaction_id
                    where 1 = 1
                    %s

                    union all

                    select r.error_category, r.reason
                    from rejected_request r
                    where 1 = 1
                    %s
                ) y
                group by y.error_category, y.reason
                order by occurrences desc
                """.formatted(scope(branchId, "t"), scope(branchId, "r"));

        return jdbc.queryForList(sql, branchParams(branchId));
    }

    /** Totals successful transaction amounts and counts by day and type. */
    public List<Map<String, Object>> dailyAmountByType(Long branchId) {
        String sql = """
                select date_format(t.created_at, '%%Y-%%m-%%d') as `day`,
                       t.type,
                       count(*) as transactions,
                       sum(t.amount) as total_amount
                from bank_transaction t
                where t.status = 'SUCCESS'
                %s
                group by date_format(t.created_at, '%%Y-%%m-%%d'), t.type
                order by `day` desc, t.type
                """.formatted(scope(branchId, "t"));

        return jdbc.queryForList(sql, branchParams(branchId));
    }


    /** Finds transactions involving the customer's accounts, optionally within one branch. */
    public PageResult customerHistory(long customerId, Long branchId, int page, int size) {
        Map<String, Object> params = branchParams(branchId);
        params.put("id", customerId);

        String accounts = """
            select account_number from account
            where customer_id = :id
            %s
            """.formatted(branchId == null ? "" : "and branch_id = :branchId");

        String where = """
            (
                t.source_account in (%1$s)
                or t.destination_account in (%1$s)
            )
            """.formatted(accounts);

        return history(where, params, page, size);
    }

    /** Finds transactions where the account sent or received money. */
    public PageResult accountHistory(String accountNumber, int page, int size) {
        String where = """
                (t.source_account = :id or t.destination_account = :id)
                """;

        return history(where, Map.of("id", accountNumber), page, size);
    }

    /** Returns matching transactions newest first, along with any failure reasons. */
    private PageResult history(String where, Map<String, Object> params, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);

        String countSql = """
                select count(*)
                from bank_transaction t
                where %s
                """.formatted(where);

        long total = jdbc.queryForObject(countSql, params, Long.class);

        Map<String, Object> paged = new HashMap<>(params);
        paged.put("limit", safeSize);
        paged.put("offset", (long) safePage * safeSize);

        String sql = """
                select %s
                from bank_transaction t
                left join failed_transaction f
                    on f.transaction_id = t.transaction_id
                where %s
                order by t.created_at desc, t.id desc
                limit :limit offset :offset
                """.formatted(HISTORY_COLUMNS, where);

        List<Map<String, Object>> rows = jdbc.queryForList(sql, paged);

        return new PageResult(rows, total, safePage, safeSize);
    }

    /** Searches account numbers by prefix and pages the results for the given customer or branch. */
    public PageResult accounts(Long branchId, Long customerId, String q, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);

        Map<String, Object> params = new HashMap<>();
        StringBuilder where = new StringBuilder("where 1 = 1");

        if (branchId != null) {
            where.append(" and a.branch_id = :branchId");
            params.put("branchId", branchId);
        }

        if (customerId != null) {
            where.append(" and a.customer_id = :customerId");
            params.put("customerId", customerId);
        }

        if (q != null && !q.isBlank()) {
            where.append(" and a.account_number like :q");
            params.put("q", q.trim() + "%");
        }

        String from = """
                from account a
                join customer c on c.customer_id = a.customer_id
                join branch b on b.branch_id = a.branch_id
                %s
                """.formatted(where);

        String countSql = """
                select count(*)
                %s
                """.formatted(from);

        long total = jdbc.queryForObject(countSql, params, Long.class);

        Map<String, Object> paged = new HashMap<>(params);
        paged.put("limit", safeSize);
        paged.put("offset", safePage * safeSize);

        String sql = """
                select %s a.account_number,
                       concat(c.first_name, ' ', c.last_name) as customer,
                       b.name as branch,
                       a.balance,
                       a.status
                %s
                order by a.account_id
                limit :limit offset :offset
                """.formatted(customerId == null ? "a.customer_id," : "", from);

        List<Map<String, Object>> rows = jdbc.queryForList(sql, paged);

        return new PageResult(rows, total, safePage, safeSize);
    }

    /** Collects balances, activity totals and chart data for a branch or the whole bank. */
    public Map<String, Object> dashboard(Long branchId) {
        Map<String, Object> params = branchParams(branchId);
        String accountWhere = branchId == null ? "" : "where branch_id = :branchId";

        Map<String, Object> d = new LinkedHashMap<>();

        d.put("customers", jdbc.queryForObject(
                branchId == null
                        ? "select count(*) from customer"
                        : """
                          select count(distinct customer_id)
                          from account
                          where branch_id = :branchId
                          """,
                params, Long.class));

        d.put("accounts", jdbc.queryForObject("""
                select count(*)
                from account
                %s
                """.formatted(accountWhere), params, Long.class));

        d.put("totalBalance", jdbc.queryForObject("""
                select coalesce(sum(balance), 0)
                from account
                %s
                """.formatted(accountWhere), params, BigDecimal.class));

        d.put("transactions", jdbc.queryForObject("""
                select count(*)
                from bank_transaction t
                where 1 = 1
                %s
                """.formatted(scope(branchId, "t")), params, Long.class));

        d.put("daily", jdbc.queryForList("""
                select date_format(t.created_at, '%%Y-%%m-%%d') as `day`,
                       t.type,
                       sum(t.amount) as total_amount
                from bank_transaction t
                where t.status = 'SUCCESS'
                and t.type in ('DEPOSIT', 'WITHDRAWAL')
                and t.created_at >= now() - interval 15 day
                %s
                group by date_format(t.created_at, '%%Y-%%m-%%d'), t.type
                order by `day`
                """.formatted(scope(branchId, "t")), params));

        d.put("byType", jdbc.queryForList("""
                select t.type, count(*) as transactions
                from bank_transaction t
                where t.status = 'SUCCESS'
                %s
                group by t.type
                order by t.type
                """.formatted(scope(branchId, "t")), params));

        d.put("byOutcome", jdbc.queryForList("""
                select s.status, sum(s.n) as transactions
                from (
                    select t.status, count(*) as n
                    from bank_transaction t
                    where 1 = 1
                    %s
                    group by t.status

                    union all

                    select 'REJECTED', count(*)
                    from rejected_request r
                    where 1 = 1
                    %s
                ) s
                group by s.status
                order by s.status
                """.formatted(scope(branchId, "t"), scope(branchId, "r")), params));

        d.put("topAccounts", topAccounts(branchId));

        return d;
    }
    /** Pages audit entries newest first and includes the error category when available. */
    public PageResult auditHistory(Long branchId, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);

        Map<String, Object> params = branchParams(branchId);

        String from = """
            from transaction_audit a
            join bank_transaction t
                on t.transaction_id = a.transaction_id
            left join failed_transaction f
                on f.transaction_id = t.transaction_id
            where 1 = 1
            %s
            """.formatted(scope(branchId, "t"));

        String countSql = """
            select count(*)
            %s
            """.formatted(from);

        long total = jdbc.queryForObject(countSql, params, Long.class);

        params.put("limit", safeSize);
        params.put("offset", (long) safePage * safeSize);

        String sql = """
            select a.transaction_id,
                   a.created_at,
                   t.type as operation,
                   a.outcome as status,
                   a.thread_name,
                   a.duration_ms,
                   case when a.outcome in ('FAILED', 'REJECTED')
                        then f.error_category
                   end as error_category
            %s
            order by a.created_at desc, a.id desc
            limit :limit offset :offset
            """.formatted(from);

        return new PageResult(
                jdbc.queryForList(sql, params),
                total,
                safePage,
                safeSize
        );
    }
}
