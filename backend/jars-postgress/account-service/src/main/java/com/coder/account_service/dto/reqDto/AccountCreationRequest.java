package com.coder.account_service.dto.reqDto;

import com.coder.account_service.entityLayer.enums.AccountType;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
public class AccountCreationRequest {
    private Long customerId;
    private Long bankId;
    private AccountType accountType;
    // no balance here: the bank decides the opening balance, not the customer
}
