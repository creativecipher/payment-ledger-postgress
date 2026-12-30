package com.coder.account_service.dto.reqDto;

import com.coder.account_service.entityLayer.enums.EntryType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

// every filter is optional
@Getter
@Setter
public class LedgerSearchRequest {
    private EntryType entryType;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate fromDate;

    // this day is included
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate toDate;

    @Min(1)
    private int page = 1;

    @Min(1)
    @Max(100)
    private int size = 10;
}
