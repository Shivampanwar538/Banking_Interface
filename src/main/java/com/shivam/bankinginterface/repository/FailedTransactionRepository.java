package com.shivam.bankinginterface.repository;

import com.shivam.bankinginterface.model.FailedTransaction;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Stores the reason a recorded transaction failed or was rejected. */
@Repository
public class FailedTransactionRepository {
    private final JdbcTemplate jdbcTemplate;
    /** Uses JDBC to write transaction failures. */
    public FailedTransactionRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }
    /** Saves the error category and reason against the transaction ID. */
    public void insert(FailedTransaction ft){
        String sql = "insert into failed_transaction (transaction_id, error_category, reason) values (?, ?, ?)";
        jdbcTemplate.update(sql, ft.transactionId(), ft.errorCategory(), ft.reason());
    }
}
