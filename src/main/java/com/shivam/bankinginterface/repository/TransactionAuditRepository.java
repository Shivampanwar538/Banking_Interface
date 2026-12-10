package com.shivam.bankinginterface.repository;

import com.shivam.bankinginterface.model.TransactionAudit;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Stores audit entries for transaction attempts. */
@Repository
public class TransactionAuditRepository {
    private final JdbcTemplate jdbcTemplate;

    /** Uses JDBC to write audit entries. */
    public TransactionAuditRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }
    /** Saves the outcome, worker thread and duration of one attempt. */
    public void insert(TransactionAudit ta) {
        String sql = "insert into transaction_audit(transaction_id, outcome, thread_name, duration_ms) values(?,?,?,?)";
        jdbcTemplate.update(sql, ta.transactionId(), ta.outcome(), ta.threadName(), ta.durationMs());
    }
}
