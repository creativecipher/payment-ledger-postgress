package com.coder.transaction_service.dto.reDto;

import com.coder.transaction_service.modelLayer.enums.TransactionDirection;
import com.coder.transaction_service.modelLayer.enums.TransactionStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;

// every filter is optional
@Getter
@Setter
public class TransactionSearchRequest {
    // the whole transaction id, or any part of the transCode
    private String search;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate fromDate;

    // this day is included
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate toDate;

    private TransactionStatus status;
    private TransactionDirection direction;
    private BigDecimal minAmount;
    private BigDecimal maxAmount;

    @Pattern(regexp = "trasId|transCreatedAt|amount|transStatus")
    private String sortBy = "transCreatedAt";
    private Sort.Direction sortDirection = Sort.Direction.DESC;

    @Min(1)
    private int page = 1;

    @Min(1)
    @Max(100)
    private int size = 10;
}
