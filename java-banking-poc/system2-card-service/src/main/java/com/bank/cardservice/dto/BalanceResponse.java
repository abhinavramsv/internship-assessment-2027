package com.bank.cardservice.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;

public record BalanceResponse(
        @JsonProperty("card_holder") String cardHolder,
        @JsonProperty("masked_card_number") String maskedCardNumber,
        BigDecimal balance) {
}
