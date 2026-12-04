package com.bank.gateway.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
public class TransactionLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String maskedCardNumber;

    private String cardNumberHash;

    @Column(name = "txn_type")
    private String type;

    @Column(precision = 19, scale = 2)
    private BigDecimal amount;

    private String status;

    private String message;

    @Column(precision = 19, scale = 2)
    private BigDecimal balanceAfter;

    private LocalDateTime createdAt;

    protected TransactionLog() {
    }

    public TransactionLog(String maskedCardNumber, String cardNumberHash, String type, BigDecimal amount,
                          String status, String message, BigDecimal balanceAfter) {
        this.maskedCardNumber = maskedCardNumber;
        this.cardNumberHash = cardNumberHash;
        this.type = type;
        this.amount = amount;
        this.status = status;
        this.message = message;
        this.balanceAfter = balanceAfter;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getMaskedCardNumber() {
        return maskedCardNumber;
    }

    public String getCardNumberHash() {
        return cardNumberHash;
    }

    public String getType() {
        return type;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getStatus() {
        return status;
    }

    public String getMessage() {
        return message;
    }

    public BigDecimal getBalanceAfter() {
        return balanceAfter;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
