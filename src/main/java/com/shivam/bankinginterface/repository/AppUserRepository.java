package com.shivam.bankinginterface.repository;

import com.shivam.bankinginterface.model.AppUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/** Stores login records and their role assignments. */
@Repository
public class AppUserRepository {
    private static final RowMapper<AppUser> MAPPER = (rs, rowNum) -> new AppUser(
            rs.getLong("user_id"),
            rs.getString("username"),
            rs.getString("password_hash"),
            rs.getString("role"),
            rs.getObject("customer_id", Long.class),
            rs.getObject("branch_id", Long.class),
            rs.getBoolean("must_change_password"));

    private final JdbcTemplate jdbcTemplate;

    /** Uses JDBC to read and update logins. */
    public AppUserRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Looks up login details by username. */
    public Optional<AppUser> findByUsername(String username) {
        String sql = """
                select user_id, username, password_hash, role, customer_id, branch_id, must_change_password from app_user where username = ?
                """;
        return jdbcTemplate.query(sql, MAPPER, username).stream().findFirst();
    }

    /** Counts all login records. */
    public int count() {
        return jdbcTemplate.queryForObject("""
                select count(*) from app_user
                """, Integer.class);
    }

    /** Saves a login with its role and any linked customer or branch. */
    public void insert(String username, String passwordHash, String role, Long customerId, Long branchId,
                       boolean mustChangePassword) {
        String sql = """
                insert into app_user (username, password_hash, role, customer_id, branch_id, must_change_password) values (?, ?, ?, ?, ?, ?)
                """;
        jdbcTemplate.update(sql, username, passwordHash, role, customerId, branchId, mustChangePassword);
    }

    /** Saves the new hash and clears the required password change. */
    public int updatePassword(long userId, String passwordHash) {
        return jdbcTemplate.update(
                """
                        update app_user set password_hash = ?, must_change_password = false where user_id = ?
                        """,
                passwordHash, userId);
    }
}