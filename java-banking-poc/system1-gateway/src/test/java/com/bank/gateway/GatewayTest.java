package com.bank.gateway;

import com.bank.gateway.client.System2Client;
import com.bank.gateway.dto.BalanceResponse;
import com.bank.gateway.dto.TransactionRequest;
import com.bank.gateway.dto.TransactionResponse;
import com.bank.gateway.model.TransactionLog;
import com.bank.gateway.repository.TransactionLogRepository;
import com.bank.gateway.util.CardUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class GatewayTest {

    private static final String JOHN_CARD = "4123456789012345";
    private static final String JANE_CARD = "4111111111111111";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TransactionLogRepository logRepository;

    @MockBean
    private System2Client system2Client;

    @BeforeEach
    void clearLogs() {
        logRepository.deleteAll();
    }

    private void saveLog(String cardNumber, String type, String amount) {
        logRepository.save(new TransactionLog(CardUtils.mask(cardNumber), CardUtils.sha256(cardNumber),
                type, new BigDecimal(amount), "APPROVED", "Transaction approved", null));
    }

    @Test
    void cardStartingWith4IsRoutedToSystem2() throws Exception {
        when(system2Client.process(any(TransactionRequest.class)))
                .thenReturn(new TransactionResponse("APPROVED", "Transaction approved", new BigDecimal("800.00")));

        mockMvc.perform(post("/transaction")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"card_number\":\"4123456789012345\",\"pin\":\"1234\",\"amount\":200,\"type\":\"withdraw\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        verify(system2Client).process(any(TransactionRequest.class));
    }

    @Test
    void unsupportedCardRangeIsDeclined() throws Exception {
        mockMvc.perform(post("/transaction")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"card_number\":\"5123456789012345\",\"pin\":\"1234\",\"amount\":200,\"type\":\"withdraw\"}"))
                .andExpect(jsonPath("$.status").value("DECLINED"))
                .andExpect(jsonPath("$.message").value("Card range not supported"));

        verify(system2Client, never()).process(any(TransactionRequest.class));
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void superAdminSeesAllTransactions() throws Exception {
        saveLog(JOHN_CARD, "withdraw", "200");
        saveLog(JANE_CARD, "topup", "50");

        mockMvc.perform(get("/admin"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("transactions", hasSize(2)));
    }

    @Test
    @WithMockUser(username = "john", roles = "CUSTOMER")
    void customerSeesOwnTransactionsAndBalance() throws Exception {
        saveLog(JOHN_CARD, "withdraw", "200");
        saveLog(JANE_CARD, "topup", "50");
        when(system2Client.getBalance(JOHN_CARD))
                .thenReturn(new BalanceResponse("John Doe", "412345******2345", new BigDecimal("800.00")));

        mockMvc.perform(get("/customer"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("transactions", hasSize(1)))
                .andExpect(model().attribute("balance", new BigDecimal("800.00")));
    }

    @Test
    @WithMockUser(username = "john", roles = "CUSTOMER")
    void customerCanTopUp() throws Exception {
        when(system2Client.process(any(TransactionRequest.class)))
                .thenReturn(new TransactionResponse("APPROVED", "Transaction approved", new BigDecimal("900.00")));

        mockMvc.perform(post("/customer/topup")
                        .param("amount", "100")
                        .param("pin", "1234")
                        .with(csrf()))
                .andExpect(redirectedUrl("/customer"))
                .andExpect(flash().attribute("resultStatus", "APPROVED"));

        verify(system2Client).process(any(TransactionRequest.class));
    }
}
