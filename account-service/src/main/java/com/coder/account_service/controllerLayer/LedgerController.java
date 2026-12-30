package com.coder.account_service.controllerLayer;

import com.coder.account_service.custom.ResponseVO;
import com.coder.account_service.dto.reqDto.LedgerSearchRequest;
import com.coder.account_service.dto.resDto.AccountSummaryResponse;
import com.coder.account_service.dto.resDto.PageResponse;
import com.coder.account_service.entityLayer.model.LedgerAudit;
import com.coder.account_service.serviceLayer.LedgerService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@CrossOrigin("*")
@RequestMapping("account")
public class LedgerController {

    private final LedgerService ledgerService;

    @GetMapping("{accountId}/ledger")
    public ResponseEntity<ResponseVO<PageResponse<LedgerAudit>>> getLedger(
            @PathVariable Long accountId,
            @Valid @ModelAttribute LedgerSearchRequest req,
            @RequestHeader(value = "X-Auth-Customer-Id",required = false) Long customerId){
        return ledgerService.getLedger(accountId,req,customerId);
    }

    @GetMapping("{accountId}/summary")
    public ResponseEntity<ResponseVO<AccountSummaryResponse>> getSummary(
            @PathVariable Long accountId,
            @RequestHeader(value = "X-Auth-Customer-Id",required = false) Long customerId){
        return ledgerService.getSummary(accountId,customerId);
    }
}
