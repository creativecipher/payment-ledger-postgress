package com.coder.transaction_service.custom.gateways;

import com.coder.transaction_service.custom.ResponseVO;
import com.coder.transaction_service.custom.exceptions.RemoteInfrastructureException;
import com.coder.transaction_service.dto.reDto.AmountTransferReqDto;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.Map;
import java.util.Set;

@Component
@RequiredArgsConstructor
@Log4j2
public class AccountServiceGateway {

    private final RestTemplate restTemplate;

    @Value("${account.service.url}")
    private String ACCOUNT_SERVICE_URL;

    @CircuitBreaker(name="transferAmountBreaker",
            fallbackMethod = "transferAmountFallbackMtd")
    public ResponseEntity<ResponseVO<Boolean>> executeRemoteTransfer(AmountTransferReqDto dto, Long customerId){
        // tell account-service who is making the transfer, so it can check the source account belongs to them
        HttpHeaders headers = new HttpHeaders();
        if(customerId!=null){
            headers.set("X-Auth-Customer-Id",customerId.toString());
        }
        HttpEntity<AmountTransferReqDto> reqDtoHttpEntity = new HttpEntity<>(dto,headers);

        return restTemplate.exchange(
                ACCOUNT_SERVICE_URL+"transfer-amount",
                HttpMethod.POST,
                reqDtoHttpEntity,
                new ParameterizedTypeReference<ResponseVO<Boolean>>() {}
        );
    }

    /**
     * 2. Target Fallback Method
     * THis handles infrastructure issues gracefully without capturing business rules exceptions
     * **/
    // fallbackMethod execution: when any service is down
    // then fallbackMethod is get executed
    // fallbackMethod must have same return type and parameter as its calling api method
    public ResponseEntity<ResponseVO<Boolean>> transferAmountFallbackMtd(AmountTransferReqDto req, Long customerId, HttpClientErrorException e){
        // HTTP 4xx means account-service is up and refused the transfer, so pass the refusal on instead of treating it as an outage
        log.warn("Transfer refused by account-service. transCode: {}. Status: {}",req.getTransCode(),e.getStatusCode());
        throw e;
    }

    public ResponseEntity<ResponseVO<Boolean>> transferAmountFallbackMtd(AmountTransferReqDto req, Long customerId, Exception e){
        log.error("Fallback is executed because account-service down so transaction cannot perform!");
        log.error("CIRCUIT BREAKER TRIGGERED for outbound call. transCode: {}. Reason: {}",req.getTransCode(),e.getMessage());
        // Throwing this guarantees our service implementation knows exactly which ledger row is stranded
        throw new RemoteInfrastructureException(
                "Account service unavailable or timed out.",
                req.getTransCode(),
                e
        );
    }



    /* ===================================================================================================== */
    /*                                  "verify-transfers"                                                   */
    /* ===================================================================================================== */

    @CircuitBreaker(name="verifyTransferBreaker",
            fallbackMethod = "verifyTransferFallbackMtd")
    public ResponseEntity<ResponseVO<Set<String>>> verifyProcessedTransaction(Set<String> transCodes){
        HttpEntity<Set<String>> reqDtoHttpEntity = new HttpEntity<>(transCodes);

        return restTemplate.exchange(
                ACCOUNT_SERVICE_URL+"verify-transfers",
                HttpMethod.POST,
                reqDtoHttpEntity,
                new ParameterizedTypeReference<ResponseVO<Set<String>>>() {}
        );
    }

    public ResponseEntity<ResponseVO<Set<String>>> verifyTransferFallbackMtd(Set<String> transCodes, Exception e){
        log.error("Fallback is executed because account-service down so transfer-verify cannot perform!");
        log.error("CIRCUIT BREAKER TRIGGERED for outbound call. transCode: {}. Reason: {}",transCodes,e.getMessage());
        // Throwing this guarantees our service implementation knows exactly which ledger row is stranded
        throw new RemoteInfrastructureException(
                "Account service unavailable or timed out.",
                "",
                e
        );
    }



}
