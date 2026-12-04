package com.bank.cardservice;

import com.bank.cardservice.config.DataLoader;
import com.bank.cardservice.dto.TransactionRequest;
import com.bank.cardservice.dto.TransactionResponse;
import com.bank.cardservice.model.Card;
import com.bank.cardservice.repository.CardRepository;
import com.bank.cardservice.security.CryptoService;
import com.bank.cardservice.service.CardService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

@SpringBootTest
class CardServiceTest {

    private static final String JOHN_CARD = "4123456789012345";

    @Autowired
    private CardService cardService;

    @Autowired
    private CardRepository cardRepository;

    @Autowired
    private CryptoService cryptoService;

    @Autowired
    private DataLoader dataLoader;

    @BeforeEach
    void resetCards() {
        cardRepository.deleteAll();
        dataLoader.seed();
    }

    private TransactionResponse send(String card, String pin, String amount, String type) {
        return cardService.process(new TransactionRequest(card, pin, new BigDecimal(amount), type));
    }

    @Test
    void withdrawWithValidCardAndPinSucceeds() {
        TransactionResponse response = send(JOHN_CARD, "1234", "200", "withdraw");
        assertEquals("APPROVED", response.status());
        assertEquals(0, new BigDecimal("800").compareTo(response.balance()));
    }

    @Test
    void topupWithValidCardAndPinSucceeds() {
        TransactionResponse response = send(JOHN_CARD, "1234", "100", "topup");
        assertEquals("APPROVED", response.status());
        assertEquals(0, new BigDecimal("1100").compareTo(response.balance()));
    }

    @Test
    void invalidCardIsDeclined() {
        TransactionResponse response = send("4000000000000000", "1234", "100", "withdraw");
        assertEquals("DECLINED", response.status());
        assertEquals("Invalid card", response.message());
    }

    @Test
    void invalidPinIsDeclined() {
        TransactionResponse response = send(JOHN_CARD, "0000", "100", "withdraw");
        assertEquals("DECLINED", response.status());
        assertEquals("Invalid PIN", response.message());
    }

    @Test
    void insufficientBalanceIsDeclined() {
        TransactionResponse response = send(JOHN_CARD, "1234", "5000", "withdraw");
        assertEquals("DECLINED", response.status());
        assertEquals("Insufficient balance", response.message());
    }

    @Test
    void pinAndCardNumberAreStoredSecurely() {
        Card card = cardService.findCard(JOHN_CARD).orElseThrow();

        assertEquals(cryptoService.sha256("1234"), card.getPinHash());
        assertNotEquals("1234", card.getPinHash());

        assertNotEquals(JOHN_CARD, card.getCardNumberEncrypted());
        assertEquals(JOHN_CARD, cryptoService.decrypt(card.getCardNumberEncrypted()));
    }
}
