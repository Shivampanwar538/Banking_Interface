package com.shivam.bankinginterface.controller;

import com.shivam.bankinginterface.model.TransactionRequest;
import com.shivam.bankinginterface.model.TransactionResult;
import com.shivam.bankinginterface.security.AppUserDetails;
import com.shivam.bankinginterface.service.AccessGuard;
import com.shivam.bankinginterface.service.TransactionService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/transactions")
public class TransactionController {
    private final TransactionService service;
    private final AccessGuard guard;

    public TransactionController(TransactionService service, AccessGuard guard) {
        this.service = service;
        this.guard = guard;
    }

    @PostMapping
    public ResponseEntity<TransactionResult> submit(@AuthenticationPrincipal AppUserDetails me,
                                                    @RequestBody TransactionRequest request) {
        guard.checkSubmit(me.user(), request);
        TransactionResult result = service.process(request);
        return switch (result.status()) {
            case "SUCCESS", "DUPLICATE" -> ResponseEntity.ok(result);
            case "REJECTED" -> ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT).body(result);
            default -> ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(result);
        };
    }
}