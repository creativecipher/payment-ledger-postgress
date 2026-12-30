package com.coder.transaction_service.dto.resDto;

import com.coder.transaction_service.modelLayer.enums.TransactionDirection;
import com.coder.transaction_service.modelLayer.enums.TransactionStatus;
import com.coder.transaction_service.modelLayer.enums.TransactionType;
import com.coder.transaction_service.modelLayer.model.Transactions;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Set;

@Getter
@Builder
public class TransactionResponse {
    private Long trasId;
    private String transCode;
    private Long fromAccount;
    private Long toAccount;
    private BigDecimal amount;
    private TransactionStatus transStatus;
    private TransactionType transType;
    private LocalDateTime transCreatedAt;
    private TransactionDirection direction; // null when no money has moved

    public static TransactionResponse of(Transactions transaction, Set<Long> customerAccounts){
        return TransactionResponse
                .builder()
                .trasId(transaction.getTrasId())
                .transCode(transaction.getTransCode())
                .fromAccount(transaction.getFromAccount())
                .toAccount(transaction.getToAccount())
                .amount(transaction.getAmount())
                .transStatus(transaction.getTransStatus())
                .transType(transaction.getTransType())
                .transCreatedAt(transaction.getTransCreatedAt())
                .direction(directionOf(transaction,customerAccounts))
                .build();
    }

    private static TransactionDirection directionOf(Transactions transaction, Set<Long> customerAccounts){
        if(transaction.getTransStatus()!=TransactionStatus.SUCCESS) return null;
        if(!customerAccounts.contains(transaction.getFromAccount())) return TransactionDirection.CREDIT;
        return customerAccounts.contains(transaction.getToAccount())
                ? TransactionDirection.INTERNAL
                : TransactionDirection.DEBIT;
    }
}
