package com.shivam.bankinginterface.controller;

import com.shivam.bankinginterface.model.PageResult;
import com.shivam.bankinginterface.repository.ReportRepository;
import com.shivam.bankinginterface.security.AppUserDetails;
import com.shivam.bankinginterface.service.AccessGuard;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Serves reports within the signed-in user's account or branch permissions. */
@RestController
@RequestMapping("/api/reports")
public class ReportController {
    private final ReportRepository reports;
    private final AccessGuard guard;

    /** Pairs report queries with access checks. */
    public ReportController(ReportRepository reports, AccessGuard guard) {
        this.reports = reports;
        this.guard = guard;
    }

    /** Returns dashboard totals for the manager's branch or the whole bank. */
    @GetMapping("/dashboard")
    public Map<String, Object> dashboard(@AuthenticationPrincipal AppUserDetails me) {
        return reports.dashboard(guard.reportBranch(me.user()));
    }

    /** Lists the ten busiest accounts by successful transaction count. */
    @GetMapping("/top-accounts")
    public List<Map<String, Object>> topAccounts(@AuthenticationPrincipal AppUserDetails me) {
        return reports.topAccounts(guard.reportBranch(me.user()));
    }

    /** Groups failures and rejected requests by category and reason. */
    @GetMapping("/failures-by-reason")
    public List<Map<String, Object>> failuresByReason(@AuthenticationPrincipal AppUserDetails me) {
        return reports.failuresByReason(guard.reportBranch(me.user()));
    }

    /** Returns daily counts and amounts for each successful transaction type. */
    @GetMapping("/daily-amount")
    public List<Map<String, Object>> dailyAmount(@AuthenticationPrincipal AppUserDetails me) {
        return reports.dailyAmountByType(guard.reportBranch(me.user()));
    }

    /** Lists accounts with more successful transactions than the given limit. */
    @GetMapping("/busy-accounts")
    public List<Map<String, Object>> busyAccounts(@AuthenticationPrincipal AppUserDetails me,
                                                  @RequestParam(defaultValue = "100") int min) {
        return reports.busyAccounts(min, guard.reportBranch(me.user()));
    }

    /** Returns one page of activity for the customer's visible accounts. */
    @GetMapping("/customer-history/{customerId}")
    public PageResult customerHistory(@AuthenticationPrincipal AppUserDetails me, @PathVariable long customerId,
                                      @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "20") int size) {
        guard.checkCustomer(me.user(), customerId);
        Long branchId = "BRANCH_MANAGER".equals(me.user().role())
                ? me.user().branchId() : null;
        return reports.customerHistory(customerId, branchId, page, size);
    }

    /** Checks access before returning a page of activity for one account. */
    @GetMapping("/account-history/{accountNumber}")
    public PageResult accountHistory(@AuthenticationPrincipal AppUserDetails me, @PathVariable String accountNumber,
                                     @RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "20") int size) {
        guard.checkAccount(me.user(), accountNumber);
        return reports.accountHistory(accountNumber, page, size);
    }
    /** Returns one page of audit entries within the user's reporting scope. */
    @GetMapping("/audit")
    public PageResult auditHistory(
            @AuthenticationPrincipal AppUserDetails me,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        return reports.auditHistory(
                guard.reportBranch(me.user()), page, size);
    }
}