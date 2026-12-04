package com.bank.gateway.controller;

import com.bank.gateway.client.System2Client;
import com.bank.gateway.config.CustomerDirectory;
import com.bank.gateway.dto.BalanceResponse;
import com.bank.gateway.dto.TransactionRequest;
import com.bank.gateway.dto.TransactionResponse;
import com.bank.gateway.model.TransactionLog;
import com.bank.gateway.repository.TransactionLogRepository;
import com.bank.gateway.service.TransactionService;
import com.bank.gateway.util.CardUtils;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.util.List;

@Controller
public class WebController {

    private final TransactionLogRepository logRepository;
    private final TransactionService transactionService;
    private final System2Client system2Client;
    private final CustomerDirectory customerDirectory;

    public WebController(TransactionLogRepository logRepository, TransactionService transactionService,
                         System2Client system2Client, CustomerDirectory customerDirectory) {
        this.logRepository = logRepository;
        this.transactionService = transactionService;
        this.system2Client = system2Client;
        this.customerDirectory = customerDirectory;
    }

    @GetMapping("/login")
    public String login() {
        return "login";
    }

    @GetMapping("/")
    public String home(Authentication authentication) {
        boolean isAdmin = authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN"));
        return isAdmin ? "redirect:/admin" : "redirect:/customer";
    }

    @GetMapping("/admin")
    public String admin(Authentication authentication, Model model) {
        List<TransactionLog> transactions = logRepository.findAllByOrderByIdDesc();
        long approved = transactions.stream().filter(t -> "APPROVED".equals(t.getStatus())).count();

        model.addAttribute("username", authentication.getName());
        model.addAttribute("transactions", transactions);
        model.addAttribute("totalCount", transactions.size());
        model.addAttribute("approvedCount", approved);
        model.addAttribute("declinedCount", transactions.size() - approved);
        return "admin";
    }

    @GetMapping("/customer")
    public String customer(Authentication authentication, Model model) {
        String cardNumber = customerDirectory.cardNumberFor(authentication.getName());
        BalanceResponse balance = system2Client.getBalance(cardNumber);

        model.addAttribute("username", authentication.getName());
        model.addAttribute("maskedCard", CardUtils.mask(cardNumber));
        model.addAttribute("cardHolder", balance != null ? balance.cardHolder() : null);
        model.addAttribute("balance", balance != null ? balance.balance() : null);
        model.addAttribute("transactions", logRepository.findByCardNumberHashOrderByIdDesc(CardUtils.sha256(cardNumber)));
        return "customer";
    }

    @PostMapping("/customer/topup")
    public String topup(Authentication authentication,
                        @RequestParam(name = "amount", required = false) BigDecimal amount,
                        @RequestParam(name = "pin", required = false) String pin,
                        RedirectAttributes redirectAttributes) {
        String cardNumber = customerDirectory.cardNumberFor(authentication.getName());
        TransactionResponse response = transactionService.process(
                new TransactionRequest(cardNumber, pin, amount, "topup"));

        redirectAttributes.addFlashAttribute("resultStatus", response.status());
        redirectAttributes.addFlashAttribute("resultMessage", response.message());
        return "redirect:/customer";
    }
}
