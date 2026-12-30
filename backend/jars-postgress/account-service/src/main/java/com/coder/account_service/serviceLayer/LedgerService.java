package com.coder.account_service.serviceLayer;

import com.coder.account_service.custom.ResponseVO;
import com.coder.account_service.dto.reqDto.LedgerSearchRequest;
import com.coder.account_service.dto.resDto.AccountSummaryResponse;
import com.coder.account_service.dto.resDto.PageResponse;
import com.coder.account_service.entityLayer.model.LedgerAudit;
import org.springframework.http.ResponseEntity;

public interface LedgerService {
    ResponseEntity<ResponseVO<PageResponse<LedgerAudit>>> getLedger(Long accountId, LedgerSearchRequest req, Long customerId);

    ResponseEntity<ResponseVO<AccountSummaryResponse>> getSummary(Long accountId, Long customerId);
}
