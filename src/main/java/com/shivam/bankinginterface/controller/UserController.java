package com.shivam.bankinginterface.controller;

import com.shivam.bankinginterface.repository.OnboardingRepository;
import com.shivam.bankinginterface.security.AppUserDetails;
import com.shivam.bankinginterface.service.OnboardingService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import com.shivam.bankinginterface.model.AppUser;
import java.util.LinkedHashMap;

import java.util.List;
import java.util.Map;

/** Handles customer onboarding, branch setup and profile lookups. */
@RestController
@RequestMapping("/api")
public class UserController {
    private final OnboardingService onboarding;
    private final OnboardingRepository repository;

    /** Connects onboarding requests and profile lookups to their data sources. */
    public UserController(OnboardingService onboarding, OnboardingRepository repository) {
        this.onboarding = onboarding;
        this.repository = repository;
    }

    /** Opens a walk-in customer's first account at the manager's branch. */
    @PostMapping("/walk-in")
    public OnboardingService.WalkInResult walkIn(@AuthenticationPrincipal AppUserDetails me,
                                                 @RequestBody OnboardingService.WalkInRequest body) {
        return onboarding.openWalkIn(me.user(), body);
    }

    /** Creates a branch manager login and returns its temporary credentials. */
    @PostMapping("/admin/managers")
    public OnboardingService.CreatedUser createManager(@RequestBody OnboardingService.ManagerRequest body) {
        return onboarding.createManager(body);
    }

    /** Lists the branches available for staff setup. */
    @GetMapping("/admin/branches")
    public List<Map<String, Object>> branches() {
        return repository.branches();
    }

    /** Lists accounts linked to the signed-in customer. */
    @GetMapping("/me/accounts")
    public List<Map<String, Object>> myAccounts(@AuthenticationPrincipal AppUserDetails me) {
        Long customerId = me.user().customerId();
        return customerId == null ? List.of() : repository.accountsOfCustomer(customerId);
    }

    /** Registers a branch and returns its ID. */
    @PostMapping("/admin/branches")
    public Map<String, Object> createBranch(@RequestBody OnboardingService.BranchRequest body) {
        return Map.of("branchId", onboarding.createBranch(body));
    }

    /** Opens another account for an existing customer at the manager's branch. */
    @PostMapping("/walk-in/{customerId}")
    public Map<String, String> additionalAccount(@AuthenticationPrincipal AppUserDetails me,
                                                 @PathVariable long customerId) {
        return Map.of("accountNumber", onboarding.openAdditionalAccount(me.user(), customerId));
    }
    /** Returns login details plus the customer or branch details for that role. */
    @GetMapping("/me/profile")
    public Map<String, Object> profile(
            @AuthenticationPrincipal AppUserDetails me) {

        AppUser user = me.user();

        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("username", user.username());
        profile.put("role", user.role());

        if ("CUSTOMER".equals(user.role())) {
            profile.putAll(repository.customerProfile(user.customerId()));
        } else if ("BRANCH_MANAGER".equals(user.role())) {
            profile.putAll(repository.branchProfile(user.branchId()));
        }

        return profile;
    }
}