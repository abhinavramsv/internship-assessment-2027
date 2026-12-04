package com.bank.cardservice.config;

import com.bank.cardservice.model.Card;
import com.bank.cardservice.repository.CardRepository;
import com.bank.cardservice.security.CryptoService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
public class DataLoader implements CommandLineRunner {

    private final CardRepository cardRepository;
    private final CryptoService cryptoService;

    public DataLoader(CardRepository cardRepository, CryptoService cryptoService) {
        this.cardRepository = cardRepository;
        this.cryptoService = cryptoService;
    }

    @Override
    public void run(String... args) {
        seed();
    }

    public void seed() {
        if (cardRepository.count() > 0) {
            return;
        }
        addCard("4123456789012345", "John Doe", "1234", "1000.00");
        addCard("4111111111111111", "Jane Smith", "4321", "500.00");
    }

    private void addCard(String cardNumber, String holder, String pin, String balance) {
        cardRepository.save(new Card(
                cryptoService.sha256(cardNumber),
                cryptoService.encrypt(cardNumber),
                CryptoService.mask(cardNumber),
                holder,
                cryptoService.sha256(pin),
                new BigDecimal(balance)));
    }
}
