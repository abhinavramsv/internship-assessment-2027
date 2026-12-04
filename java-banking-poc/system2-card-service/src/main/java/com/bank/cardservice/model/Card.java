package com.bank.cardservice.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

import java.math.BigDecimal;

@Entity
public class Card {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String cardNumberHash;

    @Column(nullable = false, length = 512)
    private String cardNumberEncrypted;

    @Column(nullable = false)
    private String maskedCardNumber;

    @Column(nullable = false)
    private String cardHolder;

    @Column(nullable = false)
    private String pinHash;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance;

    protected Card() {
    }

    public Card(String cardNumberHash, String cardNumberEncrypted, String maskedCardNumber,
                String cardHolder, String pinHash, BigDecimal balance) {
        this.cardNumberHash = cardNumberHash;
        this.cardNumberEncrypted = cardNumberEncrypted;
        this.maskedCardNumber = maskedCardNumber;
        this.cardHolder = cardHolder;
        this.pinHash = pinHash;
        this.balance = balance;
    }

    public Long getId() {
        return id;
    }

    public String getCardNumberHash() {
        return cardNumberHash;
    }

    public String getCardNumberEncrypted() {
        return cardNumberEncrypted;
    }

    public String getMaskedCardNumber() {
        return maskedCardNumber;
    }

    public String getCardHolder() {
        return cardHolder;
    }

    public String getPinHash() {
        return pinHash;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public void setBalance(BigDecimal balance) {
        this.balance = balance;
    }
}
