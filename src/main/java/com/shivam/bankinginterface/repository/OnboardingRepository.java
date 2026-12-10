package com.shivam.bankinginterface.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Stores new customers, accounts and branches and reads profile details. */
@Repository
public class OnboardingRepository {
    private final JdbcTemplate jdbcTemplate;

    /** Uses JDBC to manage customer, account and branch records. */
    public OnboardingRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Saves a customer and returns the new customer ID. */
    public long insertCustomer(String firstName, String lastName, String email, String phone, String address,
                               LocalDate dateOfBirth) {
        return insertReturningId("""
                insert into customer (first_name, last_name, email, phone_number, address, date_of_birth) values (?, ?, ?, ?, ?, ?)
                """, firstName, lastName, email, phone, address, dateOfBirth);
    }

    /** Opens an active account with a temporary number and zero balance. */
    public long insertAccount(long customerId, long branchId, String temporaryNumber) {
        return insertReturningId("""
                insert into account (customer_id, branch_id, account_number, balance, status) values (?, ?, ?, 0.00, 'ACTIVE')
                """, customerId, branchId, temporaryNumber);
    }

    /** Replaces the temporary account number with its permanent number. */
    public void setAccountNumber(long accountId, String accountNumber) {
        jdbcTemplate.update("""
                update account set account_number = ? where account_id = ?
                """, accountNumber, accountId);
    }

    /** Lists branch details in branch ID order. */
    public List<Map<String, Object>> branches() {
        return jdbcTemplate.queryForList("""
                select branch_id, name, ifsc_code, city, state from branch order by branch_id
                """);
    }

    /** Lists the customer's account numbers, balances and statuses. */
    public List<Map<String, Object>> accountsOfCustomer(long customerId) {
        return jdbcTemplate.queryForList(
                """
                        select account_number, balance, status from account where customer_id = ? order by account_id
                        """,
                customerId);
    }

    /** Runs an insert and returns the ID assigned by the database. */
    private long insertReturningId(String sql, Object... args) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++) {
                ps.setObject(i + 1, args[i]);
            }
            return ps;
        }, keys);
        return keys.getKey().longValue();
    }

    /** Saves a branch and returns the new branch ID. */
    public long insertBranch(String name, String ifscCode, String address, String city, String state, String postalCode) {
        return insertReturningId("""
                insert into branch (name, ifsc_code, address, city, state, postal_code) values (?, ?, ?, ?, ?, ?)
                """, name, ifscCode, address, city, state, postalCode);
    }

    /** Checks whether the customer ID is registered. */
    public boolean customerExists(long customerId) {
        Integer count = jdbcTemplate.queryForObject("""
                select count(*) from customer where customer_id = ?
                """,
                Integer.class, customerId);
        return count != null && count > 0;
    }
    /** Reads the customer's personal and contact details for their profile. */
    public Map<String, Object> customerProfile(long customerId) {
        return jdbcTemplate.queryForMap("""
            select customer_id, first_name, last_name,
                   email, phone_number, date_of_birth, address
            from customer
            where customer_id = ?
            """, customerId);
    }

    /** Reads the branch name, location and IFSC code for a manager's profile. */
    public Map<String, Object> branchProfile(long branchId) {
        return jdbcTemplate.queryForMap("""
            select branch_id, name as branch_name,
                   ifsc_code, city, state
            from branch
            where branch_id = ?
            """, branchId);
    }
}