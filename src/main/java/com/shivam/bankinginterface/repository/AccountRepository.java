package com.shivam.bankinginterface.repository;

import com.shivam.bankinginterface.model.Account;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.Optional;

/** Reads accounts and updates their balances and statuses. */
@Repository
public class AccountRepository {
    private final JdbcTemplate jdbcTemplate;
    /** Uses JDBC to read and update account rows. */
    public AccountRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }
    private static final RowMapper<Account> mapper = (rs, rowNum) -> new Account(
            rs.getLong("account_id"),
            rs.getLong("customer_id"),
            rs.getLong("branch_id"),
            rs.getString("account_number"),
            rs.getBigDecimal("balance"),
            rs.getString("status"));
    /** Looks up an account by its public account number. */
    public Optional<Account> findByAccountNumber(String accountNumber){
        String sql = "select account_id, customer_id, branch_id, account_number, balance, status from account where account_number = ?";
        return jdbcTemplate.query(sql, mapper, accountNumber).stream().findFirst();
    }
    /** Adds a signed amount directly to the stored balance. */
    public int addToBalance(long accountId , BigDecimal amount){
        String sql = "update account set balance = balance + ? where account_id = ?";
        return jdbcTemplate.update(sql, amount, accountId);
    }
    /** Locks the account row until the current database transaction ends. */
    public Optional<Account> findByIdForUpdate(long accountId) {
        String sql = "SELECT account_id, customer_id, branch_id, account_number, balance, status FROM account WHERE account_id = ? FOR UPDATE";
        return jdbcTemplate.query(sql, mapper, accountId).stream().findFirst();
    }
    /** Checks whether the customer holds any account at the branch. */
    public boolean customerHasAccountInBranch(long customerId, long branchId) {
        Integer n = jdbcTemplate.queryForObject(
                """
                        select count(*) from account where customer_id = ? and branch_id = ?
                        """, Integer.class, customerId, branchId);
        return n != null && n > 0;
    }
    /** Saves the new status and returns the number of rows updated. */
    public int updateStatus(long accountId, String status) {
        return jdbcTemplate.update("""
            update account set status = ? where account_id = ?
            """, status, accountId);
    }
}
