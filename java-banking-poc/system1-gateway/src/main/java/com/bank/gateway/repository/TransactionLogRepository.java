package com.bank.gateway.repository;

import com.bank.gateway.model.TransactionLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TransactionLogRepository extends JpaRepository<TransactionLog, Long> {

    List<TransactionLog> findAllByOrderByIdDesc();

    List<TransactionLog> findByCardNumberHashOrderByIdDesc(String cardNumberHash);
}
