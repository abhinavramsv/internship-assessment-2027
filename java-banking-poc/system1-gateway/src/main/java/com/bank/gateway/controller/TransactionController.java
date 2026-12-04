package com.bank.gateway.controller;

import com.bank.gateway.dto.TransactionRequest;
import com.bank.gateway.dto.TransactionResponse;
import com.bank.gateway.service.TransactionService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TransactionController {

    private final TransactionService transactionService;

    public TransactionController(TransactionService transactionService) {
        this.transactionService = transactionService;
    }

    @PostMapping("/transaction")
    public TransactionResponse transaction(@RequestBody TransactionRequest request) {
        return transactionService.process(request);
    }
}
