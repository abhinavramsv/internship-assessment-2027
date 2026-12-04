package com.bank.cardservice.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record TransactionResponse(String status, String message, BigDecimal balance) {

    public static TransactionResponse approved(BigDecimal balance) {
        return new TransactionResponse("APPROVED", "Transaction approved", balance);
    }

    public static TransactionResponse declined(String message) {
        return new TransactionResponse("DECLINED", message, null);
    }
}
