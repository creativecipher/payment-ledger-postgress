package com.coder.transaction_service.serviceLayer;

import com.coder.transaction_service.custom.ResponseVO;
import com.coder.transaction_service.dto.reDto.TransactionSearchRequest;
import com.coder.transaction_service.dto.reDto.TransactionsRequest;
import com.coder.transaction_service.dto.resDto.PageResponse;
import com.coder.transaction_service.dto.resDto.TransactionResponse;
import com.coder.transaction_service.modelLayer.enums.TransactionStatus;
import com.coder.transaction_service.modelLayer.model.Transactions;
import org.springframework.http.ResponseEntity;

import java.util.Map;

public interface TransactionsService {
    ResponseEntity createTransaction(TransactionsRequest req, Long customerId);

    ResponseEntity<ResponseVO<Transactions>> findByTransCode(String transCode, Long customerId);

    ResponseEntity<ResponseVO<PageResponse<TransactionResponse>>> getMyTransactions(TransactionSearchRequest req, Long customerId);

    ResponseEntity<ResponseVO<Map<TransactionStatus,Long>>> getMyStatusCounts(Long customerId);
}
