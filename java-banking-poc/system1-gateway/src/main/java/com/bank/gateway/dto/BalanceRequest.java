package com.bank.gateway.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record BalanceRequest(@JsonProperty("card_number") String cardNumber) {
}
