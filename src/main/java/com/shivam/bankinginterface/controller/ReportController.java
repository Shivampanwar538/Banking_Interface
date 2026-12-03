package com.shivam.bankinginterface.controller;

import com.shivam.bankinginterface.model.PageResult;
import com.shivam.bankinginterface.repository.ReportRepository;
import com.shivam.bankinginterface.security.AppUserDetails;
import com.shivam.bankinginterface.service.AccessGuard;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/reports")
public class ReportController {
    private final ReportRepository reports;
    private final AccessGuard guard;

    public ReportController(ReportRepository reports, AccessGuard guard) {
        this.reports = reports;
        this.guard = guard;
    }

    @GetMapping("/dashboard")
    public Map<String, Object> dashboard(@AuthenticationPrincipal AppUserDetails me) {
        return reports.dashboard(guard.reportBranch(me.user()));
    }

    @GetMapping("/top-accounts")
    public List<Map<String, Object>> topAccounts(@AuthenticationPrincipal AppUserDetails me) {
        return reports.topAccounts(guard.reportBranch(me.user()));
    }

    @GetMapping("/failures-by-reason")
    public List<Map<String, Object>> failuresByReason(@AuthenticationPrincipal AppUserDetails me) {
        return reports.failuresByReason(guard.reportBranch(me.user()));
    }

    @GetMapping("/daily-amount")
    public List<Map<String, Object>> dailyAmount(@AuthenticationPrincipal AppUserDetails me) {
        return reports.dailyAmountByType(guard.reportBranch(me.user()));
    }

    @GetMapping("/busy-accounts")
    public List<Map<String, Object>> busyAccounts(@AuthenticationPrincipal AppUserDetails me,
                                                  @RequestParam(defaultValue = "100") int min) {
        return reports.busyAccounts(min, guard.reportBranch(me.user()));
    }

    @GetMapping("/customer-history/{customerId}")
    public PageResult customerHistory(@AuthenticationPrincipal AppUserDetails me, @PathVariable long customerId,
                                      @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "20") int size) {
        guard.checkCustomer(me.user(), customerId);
        Long branchId = "BRANCH_MANAGER".equals(me.user().role())
                ? me.user().branchId() : null;
        return reports.customerHistory(customerId, branchId, page, size);
    }

    @GetMapping("/account-history/{accountNumber}")
    public PageResult accountHistory(@AuthenticationPrincipal AppUserDetails me, @PathVariable String accountNumber,
                                     @RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "20") int size) {
        guard.checkAccount(me.user(), accountNumber);
        return reports.accountHistory(accountNumber, page, size);
    }
    @GetMapping("/audit")
    public PageResult auditHistory(
            @AuthenticationPrincipal AppUserDetails me,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        return reports.auditHistory(
                guard.reportBranch(me.user()), page, size);
    }
}