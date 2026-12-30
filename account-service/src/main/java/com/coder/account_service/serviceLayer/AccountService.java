package com.coder.account_service.serviceLayer;

import com.coder.account_service.custom.ResponseVO;
import com.coder.account_service.dto.reqDto.AccountCreationRequest;
import com.coder.account_service.dto.reqDto.AmountTransferReqDto;
import com.coder.account_service.dto.resDto.AccountResponse;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.List;
import java.util.Set;

public interface AccountService {
    public ResponseEntity createAccount(AccountCreationRequest req, Long customerId);

    ResponseEntity<ResponseVO<List<AccountResponse>>> getMyAccounts(Long customerId);
    public ResponseEntity<ResponseVO<Boolean>> transferAmount(AmountTransferReqDto req, Long customerId);

 //   ResponseEntity<ResponseVO<Boolean>> verifyProcessedTransaction(String transCode);
    ResponseEntity<ResponseVO<Set<String>>> verifyProcessedTransactions(Set<String> transCode);

    ResponseEntity<ResponseVO<Set<String>>> settleTransfers(List<AmountTransferReqDto> transfers);
}
