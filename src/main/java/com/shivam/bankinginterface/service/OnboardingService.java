package com.shivam.bankinginterface.service;

import com.shivam.bankinginterface.exception.BadRequestException;
import com.shivam.bankinginterface.exception.ConflictException;
import com.shivam.bankinginterface.model.AppUser;
import com.shivam.bankinginterface.repository.AppUserRepository;
import com.shivam.bankinginterface.repository.OnboardingRepository;
import com.shivam.bankinginterface.security.TemporaryPassword;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.UUID;
import java.util.regex.Pattern;

/** Opens customer accounts and registers branches and manager logins. */
@Service
public class OnboardingService {
    /** Holds the personal details needed to register a walk-in customer. */
    public record WalkInRequest(String firstName, String lastName, String email, String phone, String address,
                                LocalDate dateOfBirth) {}
    /** Returns the new customer ID, account number and first-login credentials. */
    public record WalkInResult(long customerId, String accountNumber, String username, String temporaryPassword) {}
    /** Names the login and branch for a new manager. */
    public record ManagerRequest(String username, long branchId) {}
    /** Returns the username and temporary password for a new login. */
    public record CreatedUser(String username, String temporaryPassword) {}
    /** Holds the name, IFSC code and address of a new branch. */
    public record BranchRequest(String name, String ifscCode, String address, String city, String state, String postalCode) {}

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern PHONE = Pattern.compile("^\\d{10,15}$");
    private static final Pattern IFSC = Pattern.compile("^[A-Z]{4}0[A-Z0-9]{6}$");
    private static final Pattern USERNAME = Pattern.compile("^[A-Za-z0-9._-]{3,50}$");

    private final OnboardingRepository repository;
    private final AppUserRepository users;
    private final PasswordEncoder encoder;

    /** Connects customer and branch records with login creation and password hashing. */
    public OnboardingService(OnboardingRepository repository, AppUserRepository users, PasswordEncoder encoder) {
        this.repository = repository;
        this.users = users;
        this.encoder = encoder;
    }

    /** Creates the customer, first zero-balance account and login in one database transaction. */
    @Transactional
    public WalkInResult openWalkIn(AppUser manager, WalkInRequest r) {
        if (!"BRANCH_MANAGER".equals(manager.role())) {
            throw new AccessDeniedException("Only branch managers open accounts");
        }
        String first = clean(r.firstName());
        String last = clean(r.lastName());
        String email = clean(r.email());
        String phone = clean(r.phone());
        String address = clean(r.address());
        LocalDate dob = r.dateOfBirth();
        require(!first.isEmpty() && first.length() <= 50, "First name is required (up to 50 characters)");
        require(!last.isEmpty() && last.length() <= 50, "Last name is required (up to 50 characters)");
        require(email.length() <= 100 && EMAIL.matcher(email).matches(), "A valid email is required");
        require(PHONE.matcher(phone).matches(), "Phone must be 10 to 15 digits");
        require(!address.isEmpty() && address.length() <= 255, "Address is required (up to 255 characters)");
        require(dob != null && dob.isBefore(LocalDate.now()) && dob.isAfter(LocalDate.of(1900, 1, 1)),
                "Date of birth must be a past date");

        String temporary = TemporaryPassword.generate();
        try {
            long customerId = repository.insertCustomer(first, last, email, phone, address, dob);
            String accountNumber = createAccount(customerId, manager.branchId());
            users.insert(email, encoder.encode(temporary), "CUSTOMER", customerId, null, true);
            return new WalkInResult(customerId, accountNumber, email, temporary);
        } catch (DuplicateKeyException e) {
            // the unique email also makes a double click safe: the second request fails here
            throw new ConflictException("A customer with this email already exists");
        }
    }

    /** Creates a login for the given branch with a temporary password. */
    @Transactional
    public CreatedUser createManager(ManagerRequest r) {
        String username = clean(r.username());
        require(USERNAME.matcher(username).matches(), "Username must be 3 to 50 letters, digits, dot, dash or underscore");
        String temporary = TemporaryPassword.generate();
        try {
            users.insert(username, encoder.encode(temporary), "BRANCH_MANAGER", null, r.branchId(), true);
            return new CreatedUser(username, temporary);
        } catch (DuplicateKeyException e) {
            throw new ConflictException("That username is already taken");
        } catch (DataIntegrityViolationException e) {
            throw new BadRequestException("Unknown branch");
        }
    }

    /** Trims surrounding spaces and treats a missing value as empty. */
    private static String clean(String value) {
        return value == null ? "" : value.trim();
    }

    /** Rejects invalid input with the supplied message. */
    private static void require(boolean ok, String message) {
        if (!ok) {
            throw new BadRequestException(message);
        }
    }

    /** Validates the branch details and returns the new branch ID. */
    @Transactional
    public long createBranch(BranchRequest r) {
        String name = clean(r.name());
        String ifsc = clean(r.ifscCode()).toUpperCase();
        String address = clean(r.address());
        String city = clean(r.city());
        String state = clean(r.state());
        String postalCode = clean(r.postalCode());
        require(!name.isEmpty() && name.length() <= 255, "Branch name is required");
        require(IFSC.matcher(ifsc).matches(), "IFSC must be 4 letters, a zero, then 6 letters or digits");
        require(!address.isEmpty() && address.length() <= 255, "Address is required");
        require(!city.isEmpty() && city.length() <= 100, "City is required");
        require(!state.isEmpty() && state.length() <= 100, "State is required");
        require(!postalCode.isEmpty() && postalCode.length() <= 20, "Postal code is required");
        try {
            return repository.insertBranch(name, ifsc, address, city, state, postalCode);
        } catch (DuplicateKeyException e) {
            throw new ConflictException("A branch with this IFSC code already exists");
        }
    }

    /** Uses the new database ID to assign a permanent account number. */
    private String createAccount(long customerId, long branchId) {
        String placeholder = "TMP" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long accountId = repository.insertAccount(customerId, branchId, placeholder);
        String accountNumber = String.format("ACC%07d", accountId);
        repository.setAccountNumber(accountId, accountNumber);
        return accountNumber;
    }

    /** Opens another account at the manager's branch using the existing customer ID. */
    @Transactional
    public String openAdditionalAccount(AppUser manager, long customerId) {
        if (!"BRANCH_MANAGER".equals(manager.role())) {
            throw new AccessDeniedException("Only branch managers open accounts");
        }
        if (!repository.customerExists(customerId)) {
            throw new BadRequestException("Customer not found");
        }
        return createAccount(customerId, manager.branchId());
    }
}