package com.shivam.bankinginterface.service;

import com.shivam.bankinginterface.exception.BadRequestException;
import com.shivam.bankinginterface.exception.ConflictException;
import com.shivam.bankinginterface.model.AppUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;


/** Checks branch registration, customer account opening and login creation. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class OnboardingServiceTest {
    @Autowired OnboardingService service;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;

    private final AppUser manager = new AppUser(0, "mgr", "x", "BRANCH_MANAGER", null, 1L, false);

    /** Builds a walk-in request with the supplied email and valid personal details. */
    private OnboardingService.WalkInRequest walkIn(String email) {
        return new OnboardingService.WalkInRequest("Test", "Person", email, "9876501234", "1 Test Road",
                LocalDate.of(1990, 1, 1));
    }

    /** Checks the first account's balance, branch and temporary login. */
    @Test
    void walkInCreatesCustomerAccountAndLogin() {
        OnboardingService.WalkInResult result = service.openWalkIn(manager, walkIn("walkin-test-1@example.com"));

        assertTrue(result.accountNumber().startsWith("ACC"));
        assertEquals(10, result.temporaryPassword().length());
        assertEquals(1, jdbc.queryForObject(
                """
                        select count(*) from customer where email = 'walkin-test-1@example.com'
                        """, Integer.class));

        Map<String, Object> account = jdbc.queryForMap(
                """
                        select balance, status, branch_id from account where account_number = ?
                        """, result.accountNumber());
        assertEquals(0, ((java.math.BigDecimal) account.get("balance")).signum());
        assertEquals("ACTIVE", account.get("status"));
        assertEquals(1L, ((Number) account.get("branch_id")).longValue());

        String hash = jdbc.queryForObject("""
                select password_hash from app_user where username = ?
                """, String.class,
                "walkin-test-1@example.com");
        assertNotEquals(result.temporaryPassword(), hash);
        assertTrue(encoder.matches(result.temporaryPassword(), hash));
        assertEquals(Boolean.TRUE, jdbc.queryForObject("""
                select must_change_password from app_user where username = ?
                """,
                Boolean.class, "walkin-test-1@example.com"));
    }

    /** Checks that a second walk-in registration cannot reuse an email. */
    @Test
    void sameEmailTwiceIsAConflict() {
        service.openWalkIn(manager, walkIn("walkin-test-2@example.com"));

        assertThrows(ConflictException.class, () -> service.openWalkIn(manager, walkIn("walkin-test-2@example.com")));
    }

    /** Checks that an administrator cannot open a walk-in account. */
    @Test
    void onlyManagersMayOpenWalkIns() {
        AppUser admin = new AppUser(1, "admin", "x", "ADMIN", null, null, false);

        assertThrows(AccessDeniedException.class, () -> service.openWalkIn(admin, walkIn("walkin-test-3@example.com")));
    }

    /** Checks invalid email, name, phone number and date of birth. */
    @Test
    void badInputIsRefused() {
        assertThrows(BadRequestException.class, () -> service.openWalkIn(manager, walkIn("not-an-email")));
        assertThrows(BadRequestException.class, () -> service.openWalkIn(manager,
                new OnboardingService.WalkInRequest("", "Person", "walkin-test-4@example.com", "9876501234",
                        "1 Road", LocalDate.of(1990, 1, 1))));
        assertThrows(BadRequestException.class, () -> service.openWalkIn(manager,
                new OnboardingService.WalkInRequest("Test", "Person", "walkin-test-5@example.com", "123",
                        "1 Road", LocalDate.of(1990, 1, 1))));
        assertThrows(BadRequestException.class, () -> service.openWalkIn(manager,
                new OnboardingService.WalkInRequest("Test", "Person", "walkin-test-6@example.com", "9876501234",
                        "1 Road", LocalDate.now().plusDays(1))));
    }

    /** Checks the new manager's role, assigned branch and temporary password length. */
    @Test
    void createManagerStoresABranchManager() {
        OnboardingService.CreatedUser created =
                service.createManager(new OnboardingService.ManagerRequest("mgr-test-1", 1));

        Map<String, Object> row = jdbc.queryForMap(
                """
                        select role, branch_id, must_change_password from app_user where username = 'mgr-test-1'
                        """);
        assertEquals("BRANCH_MANAGER", row.get("role"));
        assertEquals(1L, ((Number) row.get("branch_id")).longValue());
        assertEquals(10, created.temporaryPassword().length());
    }

    /** Checks for a missing branch and an already registered username. */
    @Test
    void createManagerRefusesUnknownBranchAndTakenUsername() {
        assertThrows(BadRequestException.class,
                () -> service.createManager(new OnboardingService.ManagerRequest("mgr-test-2", 99999)));

        service.createManager(new OnboardingService.ManagerRequest("mgr-test-3", 1));
        assertThrows(ConflictException.class,
                () -> service.createManager(new OnboardingService.ManagerRequest("mgr-test-3", 1)));
    }

    /** Checks that the returned ID identifies the new branch. */
    @Test
    void createBranchStoresABranch() {
        long id = service.createBranch(new OnboardingService.BranchRequest(
                "Test Branch", "TEST0000001", "1 Test Road", "Chandigarh", "Chandigarh", "160017"));

        assertEquals(1, jdbc.queryForObject("""
                select count(*) from branch where branch_id = ?
                """, Integer.class, id));
    }

    /** Checks that two branches cannot share an IFSC code. */
    @Test
    void duplicateIfscIsAConflict() {
        OnboardingService.BranchRequest request = new OnboardingService.BranchRequest(
                "Test Branch", "TEST0000002", "1 Test Road", "Chandigarh", "Chandigarh", "160017");
        service.createBranch(request);

        assertThrows(ConflictException.class, () -> service.createBranch(request));
    }

    /** Checks that an invalid IFSC code prevents branch registration. */
    @Test
    void badIfscIsRefused() {
        assertThrows(BadRequestException.class, () -> service.createBranch(new OnboardingService.BranchRequest(
                "Test Branch", "BAD", "1 Test Road", "Chandigarh", "Chandigarh", "160017")));
    }

    /** Checks that a second account uses the same customer and login. */
    @Test
    void additionalAccountReusesCustomerAndLogin() {
        var first = service.openWalkIn(manager, walkIn("walkin-extra@example.com"));
        long customerId = first.customerId();
        String number = service.openAdditionalAccount(manager, customerId);
        assertNotEquals(first.accountNumber(), number);
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from customer where email = ?
                """, Integer.class, "walkin-extra@example.com"));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from app_user where customer_id = ?
                """, Integer.class, customerId));
        assertEquals(2, jdbc.queryForObject("""
                select count(*) from account where customer_id = ?
                """, Integer.class, customerId));
        Map<String, Object> account = jdbc.queryForMap("""
                select customer_id, branch_id, balance, status from account where account_number = ?
                """, number);
        assertEquals(customerId, ((Number) account.get("customer_id")).longValue());
        assertEquals(manager.branchId().longValue(), ((Number) account.get("branch_id")).longValue());
        assertEquals(0, ((java.math.BigDecimal) account.get("balance")).signum());
        assertEquals("ACTIVE", account.get("status"));
    }

    /** Checks that opening another account requires an existing customer and a branch manager. */
    @Test
    void additionalAccountRejectsMissingCustomerAndNonManagers() {
        assertThrows(BadRequestException.class, () -> service.openAdditionalAccount(manager, -1L));
        AppUser admin = new AppUser(1, "admin", "x", "ADMIN", null, null, false);
        AppUser customer = new AppUser(2, "cust", "x", "CUSTOMER", 2L, null, false);
        assertThrows(AccessDeniedException.class, () -> service.openAdditionalAccount(admin, 2L));
        assertThrows(AccessDeniedException.class, () -> service.openAdditionalAccount(customer, 2L));
    }
}