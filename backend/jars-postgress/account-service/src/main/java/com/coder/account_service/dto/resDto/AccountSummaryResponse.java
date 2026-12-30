package com.coder.account_service.dto.resDto;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.math.BigDecimal;
import java.util.List;

@Getter
@AllArgsConstructor
public class AccountSummaryResponse {
    private BigDecimal totalCredits;
    private BigDecimal totalDebits;
    private long totalTransactions; // only payments that moved money have a ledger entry
    private List<MonthlyTotalResponse> monthly; // oldest month first, months without payments are 0
}
