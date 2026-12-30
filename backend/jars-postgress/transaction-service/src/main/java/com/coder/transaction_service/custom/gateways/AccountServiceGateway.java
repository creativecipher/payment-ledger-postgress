package com.coder.transaction_service.custom.gateways;

import com.coder.transaction_service.custom.ResponseVO;
import com.coder.transaction_service.custom.exceptions.RemoteInfrastructureException;
import com.coder.transaction_service.dto.reDto.AmountTransferReqDto;
import com.coder.transaction_service.dto.reDto.CustomerAccount;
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

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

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
    /*                                  "settle-transfers"                                                   */
    /* ===================================================================================================== */

    @CircuitBreaker(name="verifyTransferBreaker",
            fallbackMethod = "verifyTransferFallbackMtd")
    // returns the codes whose money moved. Account-service closes the others, so they can never move money later
    public ResponseEntity<ResponseVO<Set<String>>> settleTransfers(List<AmountTransferReqDto> transfers){
        HttpEntity<List<AmountTransferReqDto>> reqDtoHttpEntity = new HttpEntity<>(transfers);

        return restTemplate.exchange(
                ACCOUNT_SERVICE_URL+"settle-transfers",
                HttpMethod.POST,
                reqDtoHttpEntity,
                new ParameterizedTypeReference<ResponseVO<Set<String>>>() {}
        );
    }

    public ResponseEntity<ResponseVO<Set<String>>> verifyTransferFallbackMtd(List<AmountTransferReqDto> transfers, Exception e){
        log.error("Fallback is executed because account-service down so transfer-verify cannot perform!");
        log.error("CIRCUIT BREAKER TRIGGERED for outbound call. transCode: {}. Reason: {}",transfers.stream().map(AmountTransferReqDto::getTransCode).toList(),e.getMessage());
        // Throwing this guarantees our service implementation knows exactly which ledger row is stranded
        throw new RemoteInfrastructureException(
                "Account service unavailable or timed out.",
                "",
                e
        );
    }

    /* ===================================================================================================== */
    /*                                  "my-accounts"                                                        */
    /* ===================================================================================================== */

    // only reads data, so when account-service is down the error simply reaches the customer
    public Set<Long> getCustomerAccountIds(Long customerId){
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Auth-Customer-Id",customerId.toString());

        ResponseVO<List<CustomerAccount>> body = restTemplate.exchange(
                ACCOUNT_SERVICE_URL+"my-accounts",
                HttpMethod.GET,
                new HttpEntity<>(headers),
                new ParameterizedTypeReference<ResponseVO<List<CustomerAccount>>>() {}
        ).getBody();
        if(body==null || body.getResult()==null){
            throw new IllegalStateException("Account service returned no account list.");
        }
        return body.getResult().stream().map(CustomerAccount::getAccountId).collect(Collectors.toSet());
    }

}
