package com.coder.transaction_service.controller;

import com.coder.transaction_service.custom.ResponseVO;
import com.coder.transaction_service.dto.reDto.TransactionSearchRequest;
import com.coder.transaction_service.dto.reDto.TransactionsRequest;
import com.coder.transaction_service.dto.resDto.PageResponse;
import com.coder.transaction_service.dto.resDto.TransactionResponse;
import com.coder.transaction_service.modelLayer.enums.TransactionStatus;
import com.coder.transaction_service.modelLayer.model.Transactions;
import com.coder.transaction_service.serviceLayer.TransactionsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("trans")
@CrossOrigin("*")
public class TransactionsController {

    private final TransactionsService transactionsService;

//    private Logger logger = LoggerFactory.getLogger(TransactionsController.class);

//    @CircuitBreaker(name="transferAmountBreaker",
//                    fallbackMethod = "transferAmountFallbackMtd")
    // move the circuit-breaker call from controller to service
    // due to Infrastructure Failures (which require a circuit breaker fallback)
    // and Business Rules Failures (which must bubble up directly to the client as an error)
    @PostMapping("create-transaction")
    ResponseEntity<ResponseVO<Transactions>> createTransaction(@RequestBody TransactionsRequest req,
                                                                 @RequestHeader(value = "X-Auth-Customer-Id",required = false) Long customerId){
        return transactionsService.createTransaction(req,customerId);
    }

//    // fallbackMethod execution: when any service is down
//    // then fallbackMethod is get executed
//    // fallbackMethod must have same return type and parameter as its calling api method
//    ResponseEntity<ResponseVO<Transactions>> transferAmountFallbackMtd(@RequestBody TransactionsRequest req,Exception e){
//        logger.error("Fallback is executed because account-service down so transaction cannot perform!");
//        return new ResponseEntity<>(null, HttpStatus.INTERNAL_SERVER_ERROR);
//    }

        @GetMapping("transCode/{transCode}")
    ResponseEntity<ResponseVO<Transactions>> findByTransCode(@PathVariable String transCode,
                                                               @RequestHeader(value = "X-Auth-Customer-Id",required = false) Long customerId){
        return transactionsService.findByTransCode(transCode,customerId);
    }

    // the customer id comes only from the login token, so nobody can ask for another customer's payments
    @GetMapping("my-transactions")
    ResponseEntity<ResponseVO<PageResponse<TransactionResponse>>> getMyTransactions(
            @Valid @ModelAttribute TransactionSearchRequest req,
            @RequestHeader(value = "X-Auth-Customer-Id",required = false) Long customerId){
        return transactionsService.getMyTransactions(req,customerId);
    }

    @GetMapping("my-status-counts")
    ResponseEntity<ResponseVO<Map<TransactionStatus,Long>>> getMyStatusCounts(
            @RequestHeader(value = "X-Auth-Customer-Id",required = false) Long customerId){
        return transactionsService.getMyStatusCounts(customerId);
    }
}
