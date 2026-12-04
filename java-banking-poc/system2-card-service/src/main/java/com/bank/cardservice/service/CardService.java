package com.bank.cardservice.service;

import com.bank.cardservice.dto.TransactionRequest;
import com.bank.cardservice.dto.TransactionResponse;
import com.bank.cardservice.model.Card;
import com.bank.cardservice.repository.CardRepository;
import com.bank.cardservice.security.CryptoService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Optional;

@Service
public class CardService {

    private static final Logger log = LoggerFactory.getLogger(CardService.class);

    private final CardRepository cardRepository;
    private final CryptoService cryptoService;

    public CardService(CardRepository cardRepository, CryptoService cryptoService) {
        this.cardRepository = cardRepository;
        this.cryptoService = cryptoService;
    }

    public Optional<Card> findCard(String cardNumber) {
        if (cardNumber == null || cardNumber.isBlank()) {
            return Optional.empty();
        }
        return cardRepository.findByCardNumberHash(cryptoService.sha256(cardNumber));
    }

    public synchronized TransactionResponse process(TransactionRequest request) {
        TransactionResponse response = authorize(request);
        log.info("card={} type={} amount={} status={} message={}",
                CryptoService.mask(request.cardNumber()), request.type(), request.amount(),
                response.status(), response.message());
        return response;
    }

    private TransactionResponse authorize(TransactionRequest request) {
        if (request.pin() == null || request.amount() == null || request.type() == null) {
            return TransactionResponse.declined("Missing required fields");
        }
        if (request.amount().compareTo(BigDecimal.ZERO) <= 0) {
            return TransactionResponse.declined("Amount must be greater than 0");
        }

        Optional<Card> found = findCard(request.cardNumber());
        if (found.isEmpty()) {
            return TransactionResponse.declined("Invalid card");
        }
        Card card = found.get();

        String inputPinHash = cryptoService.sha256(request.pin());
        if (!inputPinHash.equals(card.getPinHash())) {
            return TransactionResponse.declined("Invalid PIN");
        }

        switch (request.type()) {
            case "withdraw" -> {
                if (card.getBalance().compareTo(request.amount()) < 0) {
                    return TransactionResponse.declined("Insufficient balance");
                }
                card.setBalance(card.getBalance().subtract(request.amount()));
            }
            case "topup" -> card.setBalance(card.getBalance().add(request.amount()));
            default -> {
                return TransactionResponse.declined("Invalid transaction type");
            }
        }

        cardRepository.save(card);
        return TransactionResponse.approved(card.getBalance());
    }
}
