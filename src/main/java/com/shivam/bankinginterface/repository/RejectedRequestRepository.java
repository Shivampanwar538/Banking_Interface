package com.shivam.bankinginterface.repository;

import com.shivam.bankinginterface.exception.ErrorCategory;
import com.shivam.bankinginterface.model.RejectedRequest;
import com.shivam.bankinginterface.model.TransactionRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Stores requests that cannot be saved as ordinary transactions. */
@Repository
public class RejectedRequestRepository {
    private final JdbcTemplate jdbcTemplate;

    /** Uses JDBC to write rejected requests. */
    public RejectedRequestRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Saves the submitted fields and the reason for rejection. */
    public void insert(RejectedRequest r) {
        String sql = "insert into rejected_request (request_ref, transaction_id, type, channel, source_account, destination_account, amount, error_category, reason) values (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        jdbcTemplate.update(sql, r.requestRef(), r.transactionId(), r.type(), r.channel(), r.sourceAccount(), r.destinationAccount(), r.amount(), r.errorCategory(), r.reason());
    }
    /** Saves the input under a new reference and returns that reference. */
    @Transactional
    public String recordMalformed(TransactionRequest r, ErrorCategory category, String reason) {
        String ref = java.util.UUID.randomUUID().toString();
        String amount = r.amount() == null ? null : r.amount().toPlainString();
        insert(new RejectedRequest(ref, cut(r.transactionId(), 100), cut(r.type(), 100), cut(r.channel(), 100), cut(r.sourceAccount(), 100), cut(r.destinationAccount(), 100), cut(amount, 100), category.name(), cut(reason, 255)));
        return ref;
    }
    /** Shortens a field to fit its database column. */
    private static String cut(String s, int max) {
        if (s == null || s.length() <= max) return s;
        return s.substring(0, max);
    }
}
