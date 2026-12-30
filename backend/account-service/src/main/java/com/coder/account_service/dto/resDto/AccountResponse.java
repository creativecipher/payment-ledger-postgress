package com.coder.account_service.dto.resDto;

import com.coder.account_service.entityLayer.enums.AccountStatus;
import com.coder.account_service.entityLayer.enums.AccountType;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;

@Getter
@Builder
public class AccountResponse {
    private Long accountId;
    private AccountType accountType;
    private AccountStatus accountStatus;
    private BigDecimal balance;
    private String bankName;
}
