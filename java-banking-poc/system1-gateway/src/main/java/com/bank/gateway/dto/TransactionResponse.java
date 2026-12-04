package com.bank.gateway.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record TransactionResponse(String status, String message, BigDecimal balance) {

    public static TransactionResponse declined(String message) {
        return new TransactionResponse("DECLINED", message, null);
    }
}
