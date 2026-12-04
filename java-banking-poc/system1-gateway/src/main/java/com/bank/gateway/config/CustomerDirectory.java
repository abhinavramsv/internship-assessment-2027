package com.bank.gateway.config;

import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class CustomerDirectory {

    private final Map<String, String> cardByUsername = Map.of(
            "john", "4123456789012345",
            "jane", "4111111111111111");

    public String cardNumberFor(String username) {
        return cardByUsername.get(username);
    }
}
