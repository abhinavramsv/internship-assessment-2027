package com.bank.cardservice.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;

public record TransactionRequest(
        @JsonProperty("card_number") String cardNumber,
        String pin,
        BigDecimal amount,
        String type) {
}
