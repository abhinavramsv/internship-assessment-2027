package com.bank.gateway.service;

import com.bank.gateway.client.System2Client;
import com.bank.gateway.dto.TransactionRequest;
import com.bank.gateway.dto.TransactionResponse;
import com.bank.gateway.model.TransactionLog;
import com.bank.gateway.repository.TransactionLogRepository;
import com.bank.gateway.util.CardUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
public class TransactionService {

    private static final Logger log = LoggerFactory.getLogger(TransactionService.class);

    private final System2Client system2Client;
    private final TransactionLogRepository logRepository;

    public TransactionService(System2Client system2Client, TransactionLogRepository logRepository) {
        this.system2Client = system2Client;
        this.logRepository = logRepository;
    }

    public TransactionResponse process(TransactionRequest request) {
        TransactionResponse response = validateAndRoute(request);
        saveLog(request, response);
        log.info("card={} type={} amount={} status={} message={}",
                CardUtils.mask(request.cardNumber()), request.type(), request.amount(),
                response.status(), response.message());
        return response;
    }

    private TransactionResponse validateAndRoute(TransactionRequest request) {
        if (isBlank(request.cardNumber())) {
            return TransactionResponse.declined("card_number is required");
        }
        if (isBlank(request.pin())) {
            return TransactionResponse.declined("pin is required");
        }
        if (request.amount() == null) {
            return TransactionResponse.declined("amount is required");
        }
        if (isBlank(request.type())) {
            return TransactionResponse.declined("type is required");
        }
        if (request.amount().compareTo(BigDecimal.ZERO) <= 0) {
            return TransactionResponse.declined("Amount must be greater than 0");
        }
        if (!request.type().equals("withdraw") && !request.type().equals("topup")) {
            return TransactionResponse.declined("Type must be withdraw or topup");
        }
        if (!request.cardNumber().startsWith("4")) {
            return TransactionResponse.declined("Card range not supported");
        }
        return system2Client.process(request);
    }

    private void saveLog(TransactionRequest request, TransactionResponse response) {
        String cardHash = isBlank(request.cardNumber()) ? null : CardUtils.sha256(request.cardNumber());
        logRepository.save(new TransactionLog(
                CardUtils.mask(request.cardNumber()),
                cardHash,
                request.type(),
                request.amount(),
                response.status(),
                response.message(),
                response.balance()));
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
