package com.shivam.bankinginterface.controller;

import com.shivam.bankinginterface.exception.BadRequestException;
import com.shivam.bankinginterface.model.AppUser;
import com.shivam.bankinginterface.repository.AppUserRepository;
import com.shivam.bankinginterface.security.AppUserDetails;
import com.shivam.bankinginterface.security.PasswordRules;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Handles sign-in, session details and password changes. */
@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private static final Logger log = LoggerFactory.getLogger(AuthController.class);

    /** Holds the username and password submitted at sign-in. */
    record LoginRequest(String username, String password) {}
    /** Holds the current password and its proposed replacement. */
    record PasswordRequest(String currentPassword, String newPassword) {}
    /** Contains the signed-in user's role, linked IDs and password-change flag. */
    record Me(String username, String role, Long customerId, Long branchId, boolean mustChangePassword) {
        /** Selects the user details the browser can see. */
        static Me of(AppUser user) {
            return new Me(user.username(), user.role(), user.customerId(), user.branchId(), user.mustChangePassword());
        }
    }

    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;
    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;

    /** Sets up password checks, user lookups and session storage. */
    public AuthController(AuthenticationManager authenticationManager,
                          SecurityContextRepository securityContextRepository,
                          AppUserRepository users, PasswordEncoder passwordEncoder) {
        this.authenticationManager = authenticationManager;
        this.securityContextRepository = securityContextRepository;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    /** Makes the CSRF token available to the browser. */
    @GetMapping("/csrf")
    public ResponseEntity<Void> csrf(HttpServletRequest request) {
        CsrfToken token = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
        if (token != null) {
            token.getToken();
        }
        return ResponseEntity.noContent().build();
    }

    /** Checks the credentials and changes the session ID on successful sign-in. */
    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest body, HttpServletRequest request,
                                   HttpServletResponse response) {
        Authentication result;
        try {
            result = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(body.username(), body.password()));
        } catch (AuthenticationException e) {
            log.warn("login failed");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "BAD_CREDENTIALS"));
        }
        request.getSession(true);
        request.changeSessionId();
        saveLogin(result, request, response);
        AppUser user = ((AppUserDetails) result.getPrincipal()).user();
        log.info("login ok userId={} role={}", user.userId(), user.role());
        return ResponseEntity.ok(Me.of(user));
    }

    /** Returns the identity stored in the current session. */
    @GetMapping("/me")
    public Me me(@AuthenticationPrincipal AppUserDetails me) {
        return Me.of(me.user());
    }

    /** Checks the current password, saves the new one and refreshes the session. */
    @PostMapping("/password")
    public Me changePassword(@AuthenticationPrincipal AppUserDetails me, @RequestBody PasswordRequest body,
                             HttpServletRequest request, HttpServletResponse response) {
        AppUser user = me.user();
        if (body.currentPassword() == null || !passwordEncoder.matches(body.currentPassword(), user.passwordHash())) {
            throw new BadRequestException("The current password is wrong");
        }
        PasswordRules.validate(body.newPassword(), body.currentPassword());
        users.updatePassword(user.userId(), passwordEncoder.encode(body.newPassword()));

        AppUser updated = users.findByUsername(user.username()).orElseThrow();
        AppUserDetails details = new AppUserDetails(updated);
        saveLogin(UsernamePasswordAuthenticationToken.authenticated(details, null, details.getAuthorities()),
                request, response);
        log.info("password changed userId={}", updated.userId());
        return Me.of(updated);
    }

    /** Stores the signed-in identity for this request and later requests. */
    private void saveLogin(Authentication authentication, HttpServletRequest request, HttpServletResponse response) {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
    }
}