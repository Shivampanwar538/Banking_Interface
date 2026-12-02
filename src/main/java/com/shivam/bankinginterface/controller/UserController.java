package com.shivam.bankinginterface.controller;

import com.shivam.bankinginterface.repository.OnboardingRepository;
import com.shivam.bankinginterface.security.AppUserDetails;
import com.shivam.bankinginterface.service.OnboardingService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class UserController {
    private final OnboardingService onboarding;
    private final OnboardingRepository repository;

    public UserController(OnboardingService onboarding, OnboardingRepository repository) {
        this.onboarding = onboarding;
        this.repository = repository;
    }

    @PostMapping("/walk-in")
    public OnboardingService.WalkInResult walkIn(@AuthenticationPrincipal AppUserDetails me,
                                                 @RequestBody OnboardingService.WalkInRequest body) {
        return onboarding.openWalkIn(me.user(), body);
    }

    @PostMapping("/admin/managers")
    public OnboardingService.CreatedUser createManager(@RequestBody OnboardingService.ManagerRequest body) {
        return onboarding.createManager(body);
    }

    @GetMapping("/admin/branches")
    public List<Map<String, Object>> branches() {
        return repository.branches();
    }

    @GetMapping("/me/accounts")
    public List<Map<String, Object>> myAccounts(@AuthenticationPrincipal AppUserDetails me) {
        Long customerId = me.user().customerId();
        return customerId == null ? List.of() : repository.accountsOfCustomer(customerId);
    }

    @PostMapping("/admin/branches")
    public Map<String, Object> createBranch(@RequestBody OnboardingService.BranchRequest body) {
        return Map.of("branchId", onboarding.createBranch(body));
    }

    @PostMapping("/walk-in/{customerId}")
    public Map<String, String> additionalAccount(@AuthenticationPrincipal AppUserDetails me,
                                                 @PathVariable long customerId) {
        return Map.of("accountNumber", onboarding.openAdditionalAccount(me.user(), customerId));
    }
}