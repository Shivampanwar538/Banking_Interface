package com.shivam.bankinginterface.simulation;

import com.shivam.bankinginterface.repository.AppUserRepository;
import com.shivam.bankinginterface.security.TemporaryPassword;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Creates demo logins for existing customers and branch managers on request. */
@SpringBootTest
@ActiveProfiles("test")
@EnabledIfSystemProperty(named = "demo.logins", matches = "true")
class DemoLoginSeedTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired TransactionTemplate transaction;

    /** Fills gaps in demo logins and writes newly issued passwords to a local file. */
    @Test
    void provisionDemoLogins() {
        assertEquals("bankinginterface", jdbc.queryForObject(
                "select lower(database())", String.class),
                "Run only against the local demo database");
        Path output = Path.of(System.getProperty("user.home"), "bms-demo-logins.tsv");
        assertFalse(Files.exists(output), "Preserve the existing credentials file before proceeding");

        transaction.executeWithoutResult(status -> {
            Map<Long, String> passwords = new HashMap<>();

            for (var customer : jdbc.queryForList("""
                    select c.customer_id, c.email, u.user_id, u.username
                    from customer c left join app_user u on u.customer_id = c.customer_id
                    order by c.customer_id
                    """)) {
                long id = ((Number) customer.get("customer_id")).longValue();
                String email = (String) customer.get("email");
                if (customer.get("user_id") == null) {
                    create(email, "CUSTOMER", id, null, passwords);
                } else if (!email.equals(customer.get("username"))) {
                    rename(((Number) customer.get("user_id")).longValue(), email);
                }
            }

            for (var branch : jdbc.queryForList("""
                    select branch_id, city from branch order by branch_id
                    """)) {
                long id = ((Number) branch.get("branch_id")).longValue();
                String city = branch.get("city").toString().toLowerCase(Locale.ROOT)
                        .replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
                String name = "manager." + (city.isEmpty() ? "branch" : city);
                if (name.length() > 28) name = name.substring(0, 28);
                var managers = jdbc.queryForList("""
                        select user_id, username from app_user
                        where role = 'BRANCH_MANAGER' and branch_id = ? order by user_id
                        """, id);
                if (managers.isEmpty()) {
                    create(managerName(name, id, null), "BRANCH_MANAGER", null, id, passwords);
                } else {
                    for (var manager : managers) {
                        long userId = ((Number) manager.get("user_id")).longValue();
                        if (manager.get("username").toString().matches("manager[0-9]+")) {
                            rename(userId, managerName(name, id, userId));
                        }
                    }
                }
            }

            assertEquals(0L, jdbc.queryForObject("""
                    select count(*) from customer c
                    where not exists (select 1 from app_user u
                        where u.customer_id = c.customer_id and u.role = 'CUSTOMER'
                        and u.username = c.email)
                    """, Long.class).longValue());
            assertEquals(0L, jdbc.queryForObject("""
                    select count(*) from branch b
                    where not exists (select 1 from app_user u
                        where u.branch_id = b.branch_id and u.role = 'BRANCH_MANAGER')
                    """, Long.class).longValue());

            List<String> lines = new ArrayList<>();
            lines.add("user_id\tusername\trole\tcustomer_id\tbranch_id\tmust_change_password\ttemporary_password\tpassword_status");
            for (var row : jdbc.queryForList("""
                    select user_id, username, role, customer_id, branch_id, must_change_password
                    from app_user order by user_id
                    """)) {
                long id = ((Number) row.get("user_id")).longValue();
                String password = passwords.get(id);
                lines.add(String.join("\t", Long.toString(id), field(row.get("username")),
                        field(row.get("role")), field(row.get("customer_id")),
                        field(row.get("branch_id")), field(row.get("must_change_password")),
                        password == null ? "" : password,
                        password == null ? "EXISTING_UNCHANGED" : "NEW_TEMPORARY"));
            }
            // Write before committing, so an I/O failure rolls back database changes.
            try {
                Files.write(output, lines, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        System.out.println("Demo login provisioning committed. Private credential file: " + output);
    }

    /** Checks username ownership before renaming a demo login. */
    private void rename(long id, String username) {
        assertTrue(users.findByUsername(username).map(u -> u.userId() == id).orElse(true),
                "Username already belongs to another user: " + username);
        assertEquals(1, jdbc.update("update app_user set username = ? where user_id = ?", username, id));
    }

    /** Adds IDs to a branch-based username when the name is already taken. */
    private String managerName(String base, long branchId, Long userId) {
        var existing = users.findByUsername(base);
        if (existing.isEmpty() || (userId != null && existing.get().userId() == userId)) return base;
        return base + "." + branchId + (userId == null ? "" : "." + userId);
    }

    /** Stores and verifies a demo login, then keeps its temporary password for export. */
    private void create(String username, String role, Long customerId, Long branchId,
                        Map<Long, String> passwords) {
        assertTrue(users.findByUsername(username).isEmpty(), "Username already exists: " + username);
        String password = TemporaryPassword.generate();
        users.insert(username, encoder.encode(password), role, customerId, branchId, true);
        var user = users.findByUsername(username).orElseThrow();
        assertEquals(role, user.role());
        assertEquals(customerId, user.customerId());
        assertEquals(branchId, user.branchId());
        assertTrue(user.mustChangePassword());
        assertTrue(encoder.matches(password, user.passwordHash()));
        passwords.put(user.userId(), password);
    }

    /** Converts a value to text and rejects tabs or line breaks in the credential file. */
    private static String field(Object value) {
        String text = value == null ? "" : value.toString();
        assertFalse(text.contains("\t") || text.contains("\n") || text.contains("\r"),
                "Invalid tab or newline in credential field");
        return text;
    }
}
