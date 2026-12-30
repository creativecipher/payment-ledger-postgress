package com.coder.account_service.dto.resDto;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.math.BigDecimal;

@Getter
@AllArgsConstructor
public class MonthlyTotalResponse {
    private String month; // for example 2026-12
    private BigDecimal credits;
    private BigDecimal debits;
}
