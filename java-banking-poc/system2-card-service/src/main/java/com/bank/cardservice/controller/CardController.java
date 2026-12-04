package com.bank.cardservice.controller;

import com.bank.cardservice.dto.BalanceRequest;
import com.bank.cardservice.dto.BalanceResponse;
import com.bank.cardservice.dto.TransactionRequest;
import com.bank.cardservice.dto.TransactionResponse;
import com.bank.cardservice.service.CardService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CardController {

    private final CardService cardService;

    public CardController(CardService cardService) {
        this.cardService = cardService;
    }

    @PostMapping("/process")
    public TransactionResponse process(@RequestBody TransactionRequest request) {
        return cardService.process(request);
    }

    @PostMapping("/balance")
    public ResponseEntity<BalanceResponse> balance(@RequestBody BalanceRequest request) {
        return cardService.findCard(request.cardNumber())
                .map(card -> ResponseEntity.ok(
                        new BalanceResponse(card.getCardHolder(), card.getMaskedCardNumber(), card.getBalance())))
                .orElse(ResponseEntity.notFound().build());
    }
}
