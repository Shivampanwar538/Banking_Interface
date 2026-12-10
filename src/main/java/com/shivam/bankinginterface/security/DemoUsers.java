package com.shivam.bankinginterface.security;

import com.shivam.bankinginterface.repository.AppUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Sets up starter logins when the user table is empty. */
@Component
@Profile("!test")
public class DemoUsers implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DemoUsers.class);

    private final AppUserRepository users;
    private final PasswordEncoder encoder;
    private final String demoPassword;

    /** Takes the configured demo password and the tools for storing hashed logins. */
    public DemoUsers(AppUserRepository users, PasswordEncoder encoder,
                     @Value("${app.demo-password:}") String demoPassword) {
        this.users = users;
        this.encoder = encoder;
        this.demoPassword = demoPassword;
    }

    /** Creates one login per role if the user table is empty. */
    @Override
    public void run(ApplicationArguments args) {
        if (users.count() > 0) {
            return;
        }
        if (demoPassword.isBlank()) {
            throw new IllegalStateException("Set DEMO_PASSWORD before initializing demo users");
        }
        String hash = encoder.encode(demoPassword);
        users.insert("admin", hash, "ADMIN", null, null, false);
        users.insert("manager1", hash, "BRANCH_MANAGER", null, 1L, false);
        users.insert("customer", hash, "CUSTOMER", 2L, null, false);
        log.info("Demo users created: admin, manager1 (branch 1), customer (customer 2)");
    }
}