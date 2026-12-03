package com.shivam.bankinginterface.controller;

import com.shivam.bankinginterface.model.AppUser;
import com.shivam.bankinginterface.model.PageResult;
import com.shivam.bankinginterface.repository.ReportRepository;
import com.shivam.bankinginterface.security.AppUserDetails;
import com.shivam.bankinginterface.service.AccountService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/accounts")
public class AccountController {
    record StatusRequest(String action) {}
    record StatusResult(String status) {}

    private final ReportRepository reports;
    private final AccountService accountService;

    public AccountController(ReportRepository reports, AccountService accountService) {
        this.reports = reports;
        this.accountService = accountService;
    }

    @GetMapping
    public PageResult list(@AuthenticationPrincipal AppUserDetails me, @RequestParam(defaultValue = "0") int page,
                           @RequestParam(defaultValue = "20") int size, @RequestParam(defaultValue = "") String q) {
        AppUser user = me.user();
        Long branchId = "BRANCH_MANAGER".equals(user.role()) ? user.branchId() : null;
        Long customerId = "CUSTOMER".equals(user.role()) ? user.customerId() : null;
        return reports.accounts(branchId, customerId, q, page, size);
    }

    @PostMapping("/{accountNumber}/status")
    public StatusResult changeStatus(@AuthenticationPrincipal AppUserDetails me, @PathVariable String accountNumber,
                                     @RequestBody StatusRequest body) {
        return new StatusResult(accountService.changeStatus(me.user(), accountNumber, body.action()));
    }
}