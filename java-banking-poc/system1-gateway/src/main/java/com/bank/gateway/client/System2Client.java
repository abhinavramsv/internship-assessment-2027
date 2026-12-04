package com.bank.gateway.client;

import com.bank.gateway.dto.BalanceRequest;
import com.bank.gateway.dto.BalanceResponse;
import com.bank.gateway.dto.TransactionRequest;
import com.bank.gateway.dto.TransactionResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class System2Client {

    private static final Logger log = LoggerFactory.getLogger(System2Client.class);

    private final RestClient restClient;

    public System2Client(@Value("${system2.url}") String system2Url) {
        this.restClient = RestClient.create(system2Url);
    }

    public TransactionResponse process(TransactionRequest request) {
        try {
            TransactionResponse response = restClient.post()
                    .uri("/process")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(TransactionResponse.class);
            return response != null ? response : TransactionResponse.declined("Empty response from card system");
        } catch (RestClientException e) {
            log.error("System 2 call failed: {}", e.getMessage());
            return TransactionResponse.declined("Card system unavailable");
        }
    }

    public BalanceResponse getBalance(String cardNumber) {
        try {
            return restClient.post()
                    .uri("/balance")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new BalanceRequest(cardNumber))
                    .retrieve()
                    .body(BalanceResponse.class);
        } catch (RestClientException e) {
            log.error("System 2 balance call failed: {}", e.getMessage());
            return null;
        }
    }
}
