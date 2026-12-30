package com.coder.transaction_service.serviceLayer.impl;

import com.coder.transaction_service.custom.ResponseVO;
import com.coder.transaction_service.custom.exceptions.BadRequestException;
import com.coder.transaction_service.custom.exceptions.RemoteInfrastructureException;
import com.coder.transaction_service.custom.exceptions.TransactionFailedException;
import com.coder.transaction_service.custom.gateways.AccountServiceGateway;
import com.coder.transaction_service.custom.helper.TransactionInternalOps;
import com.coder.transaction_service.dataLayer.TransactionSpecifications;
import com.coder.transaction_service.dataLayer.TransactionsRepository;
import com.coder.transaction_service.dto.reDto.AmountTransferReqDto;
import com.coder.transaction_service.dto.reDto.TransactionSearchRequest;
import com.coder.transaction_service.dto.reDto.TransactionsRequest;
import com.coder.transaction_service.dto.resDto.PageResponse;
import com.coder.transaction_service.dto.resDto.TransactionResponse;
import com.coder.transaction_service.modelLayer.enums.TransactionStatus;
import com.coder.transaction_service.modelLayer.enums.TransactionType;
import com.coder.transaction_service.modelLayer.model.Transactions;
import com.coder.transaction_service.serviceLayer.TransactionsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Log4j2
public class TransactionsServiceImpl implements TransactionsService {

    private final TransactionsRepository transactionsRepository;

//    private final Logger logger = LoggerFactory.getLogger(TransactionsServiceImpl.class);

//    private final RestTemplate restTemplate;

    // cannot add final keyword
    // -> as we cannot use @RequiredArgsConstructor with @Value
//    @Value("${account.service.url}")
//    private String ACCOUNT_SERVICE_URL;

    private final AccountServiceGateway accountServiceGateway;

    private final TransactionInternalOps transactionInternalOps;

    public ResponseEntity<ResponseVO<Transactions>> createTransaction(TransactionsRequest req, Long customerId) {

        TransactionType transactionType = transactionInternalOps.validateTransactionRequest(req);

        String transCode = req.getTransCode().trim();

        Optional<Transactions> existingTransactions = transactionsRepository.findByTransCode(transCode);
        if(existingTransactions.isPresent()){
            checkSamePayment(existingTransactions.get(),req,customerId);
            log.info("Idempotency key hit detected for transCode: {}, Processing transparent playback.",transCode);
            return handleIdempotentPlayback(existingTransactions.get());
        }

        // 1. Pre-build the transaction log to guarantee we don't lose the record on unexpected errors
//        Transactions transaction = new Transactions();
//        transaction.setTransCode(transCode);
//        transaction.setFromAccount(req.getFromAccount());
//        transaction.setToAccount(req.getToAccount());
//        transaction.setAmount(req.getAmount());
//        transaction.setTransType(transactionType);
//        transaction.setTransCreatedAt(LocalDateTime.now());
//        transaction.setTransStatus(TransactionStatus.INITIALED);
//        transaction = transactionsRepository.save(transaction);

        Transactions transaction = transactionInternalOps.initializaLedgerRecord(transCode,req,transactionType);

        AmountTransferReqDto amountTransferReqDto = AmountTransferReqDto
                .builder()
                .amount(req.getAmount())
                .fromAccount(req.getFromAccount())
                .toAccount(req.getToAccount())
                .transCode(transCode)
                .build();
        try{
            ResponseEntity<ResponseVO<Boolean>> response = accountServiceGateway.executeRemoteTransfer(amountTransferReqDto,customerId);

            if(response.getStatusCode().is2xxSuccessful() && response.getBody()!=null){
                ResponseVO<Boolean> res = response.getBody();
                if(res.getStatusCode()==HttpStatus.OK.value() && Boolean.TRUE.equals(res.getResult())){
                    // STEP 3A: Finalize SUCCESS in an isolated transact
                    transaction = transactionInternalOps.finalizeLedgerRecord(transaction.getTrasId(), TransactionStatus.SUCCESS, "Amount is transferred successfully!", HttpStatus.CREATED);

                    ResponseVO<Transactions> successVo = new ResponseVO<>();
                    successVo.setStatusCode(HttpStatus.CREATED.value());
                    successVo.setMsg("Amount transferred successfully!");
                    successVo.setResult(transaction);
                    return new ResponseEntity<>(successVo, HttpStatus.CREATED);
                }else{
                    log.error("Error occurred while transferring amount for tranCode {} : {}",transCode, res.getMsg());
                    transaction = transactionInternalOps.finalizeLedgerRecord(transaction.getTrasId(),TransactionStatus.FAILED,"Transfer rejected: "+res.getMsg(),HttpStatus.UNPROCESSABLE_ENTITY);

                    ResponseVO<Transactions> failVo = new ResponseVO<>();
                    failVo.setStatusCode(HttpStatus.UNPROCESSABLE_ENTITY.value());
                    failVo.setMsg("Transfer rejected: " + res.getMsg());
                    failVo.setResult(transaction);
                    return new ResponseEntity<>(failVo, HttpStatus.UNPROCESSABLE_ENTITY);
                }
            }

            // Fallback safety catch-all for weird non-2xx scenarios not managed by the gateway
            // Fixed: Explicitly handle non-2xx raw payloads that slipped through standard Gateway filter limits
            log.warn("Account service returned unmanaged non-2xx status code {} for transCode: {}", response.getStatusCode(), transCode);
            transaction = transactionInternalOps.finalizeLedgerRecord(transaction.getTrasId(), TransactionStatus.SUSPENDED, "Received unmanaged non-2xx status infrastructure response", HttpStatus.ACCEPTED);
            return transactionInternalOps.handleUncertainStateByCode(transCode);
        }catch(RemoteInfrastructureException e){
            log.error("NETWORK TIMEOUT / DOWNSTREAM OUTAGE DETECTED for transCode: {}. Moving to SUSPENDED statUS.", transCode, e);
            // Explicitly update db row state to SUSPENDED to prevent connection leaks
            transaction = transactionInternalOps.finalizeLedgerRecord(transaction.getTrasId(),TransactionStatus.SUSPENDED,"Infrastructure failure during execution",HttpStatus.ACCEPTED);
            throw e;
        }catch(HttpClientErrorException e){
            log.error("Client side exception (HTTP 4xx) from Account Service for transCode: {}", transCode, e);
            transaction = transactionInternalOps.finalizeLedgerRecord(transaction.getTrasId(),TransactionStatus.FAILED,"Account service rejected payload",HttpStatus.BAD_REQUEST);
            throw new BadRequestException(extractRefusalReason(e));
        }catch (TransactionFailedException e) {
            throw e; // Re-throw business exceptions clean
        } catch (Exception e) {
            // Catch-all for unexpected local exceptions (like JSON parsing glitches)
            log.error("Unexpected exception occurred while transferring amount for transCode: {}", transCode, e);

            // FIX: Force update status to SUSPENDED to prevent data locking on local software anomalies
            transaction = transactionInternalOps.finalizeLedgerRecord(transaction.getTrasId(), TransactionStatus.SUSPENDED, "Internal system error processing transaction", HttpStatus.ACCEPTED);
            return transactionInternalOps.handleUncertainStateByCode(transCode);
        }
    }

    @Override
    public ResponseEntity<ResponseVO<Transactions>> findByTransCode(String transCode, Long customerId) {

        if(transCode==null || transCode.trim().isEmpty()){
            throw new BadRequestException("Requested Transaction Code should not be empty!");
        }
        // a payment of other customers gets the same answer as an unknown code
        return transactionsRepository.findByTransCode(transCode)
                .filter(transaction -> isVisibleTo(accountsOf(customerId),transaction))
                .map(transaction -> {
                    ResponseVO<Transactions> responseVO = new ResponseVO<>();
                    responseVO.setResult(transaction);
                    responseVO.setMsg("Transaction is found!");
                    responseVO.setStatusCode(HttpStatus.OK.value());
                    return new ResponseEntity<>(responseVO,HttpStatus.OK);
                })
                .orElseGet(() -> {
                    ResponseVO<Transactions> responseVO = new ResponseVO<>();
                    responseVO.setMsg("Transaction not found!");
                    responseVO.setStatusCode(HttpStatus.NOT_FOUND.value());
                    return new ResponseEntity<>(responseVO,HttpStatus.NOT_FOUND);
                });
    }

    @Override
    public ResponseEntity<ResponseVO<PageResponse<TransactionResponse>>> getMyTransactions(TransactionSearchRequest req, Long customerId) {
        Set<Long> accountIds = accountsOf(customerId);

        // the id decides the order of rows with equal values, so no row is shown twice or skipped between pages
        Sort sort = Sort.by(req.getSortDirection(),req.getSortBy()).and(Sort.by(Sort.Direction.DESC,"trasId"));
        PageRequest pageRequest = PageRequest.of(req.getPage()-1,req.getSize(),sort);

        Page<TransactionResponse> transactions = accountIds.isEmpty()
                ? Page.empty(pageRequest)
                : transactionsRepository.findAll(TransactionSpecifications.matching(req,accountIds),pageRequest)
                        .map(transaction -> TransactionResponse.of(transaction,accountIds));

        return ok("Transactions found: "+transactions.getTotalElements(), PageResponse.of(transactions));
    }

    @Override
    public ResponseEntity<ResponseVO<Map<TransactionStatus,Long>>> getMyStatusCounts(Long customerId) {
        Set<Long> accountIds = accountsOf(customerId);

        Map<TransactionStatus,Long> counts = new EnumMap<>(TransactionStatus.class);
        for(TransactionStatus status : TransactionStatus.values()){
            counts.put(status,0L);
        }
        if(!accountIds.isEmpty()){
            transactionsRepository.countByStatus(accountIds).forEach(count -> counts.put(count.getStatus(),count.getTotal()));
        }
        return ok("Status counts found!", counts);
    }

    // same rule as TransactionSpecifications: the sender always sees the payment, the receiver only when it succeeded
    private boolean isVisibleTo(Set<Long> accountIds, Transactions transaction){
        return accountIds.contains(transaction.getFromAccount())
                || (transaction.getTransStatus()==TransactionStatus.SUCCESS && accountIds.contains(transaction.getToAccount()));
    }

    private Set<Long> accountsOf(Long customerId){
        if(customerId==null){
            throw new BadRequestException("Please log in again to see your transactions.");
        }
        return accountServiceGateway.getCustomerAccountIds(customerId);
    }

    private <T> ResponseEntity<ResponseVO<T>> ok(String msg, T result){
        ResponseVO<T> responseVO = new ResponseVO<>();
        responseVO.setStatusCode(HttpStatus.OK.value());
        responseVO.setMsg(msg);
        responseVO.setResult(result);
        return new ResponseEntity<>(responseVO,HttpStatus.OK);
    }

    // account-service sends its error as JSON, only the "message" part is meant for the customer
    private String extractRefusalReason(HttpClientErrorException e){
        try{
            Map<String,Object> errorBody = e.getResponseBodyAs(new ParameterizedTypeReference<Map<String,Object>>() {});
            if(errorBody!=null && errorBody.get("message")!=null){
                return errorBody.get("message").toString();
            }
        }catch(Exception parseException){
            log.warn("Could not read the refusal reason from Account Service response", parseException);
        }
        return "Transfer was refused by account service.";
    }

    // a used code is only replayed for the same payment by the same customer
    // the message never says whose payment it was
    private void checkSamePayment(Transactions existing, TransactionsRequest req, Long customerId){
        boolean samePayment = existing.getFromAccount().equals(req.getFromAccount())
                && Objects.equals(existing.getToAccount(),req.getToAccount())
                && existing.getAmount().compareTo(req.getAmount())==0;
        if(!samePayment || !accountsOf(customerId).contains(existing.getFromAccount())){
            throw new BadRequestException("Transaction code is already used for a different transfer.");
        }
    }

    private ResponseEntity<ResponseVO<Transactions>> handleIdempotentPlayback(Transactions existingTransaction){
        ResponseVO<Transactions> responseVO = new ResponseVO<>();
        switch(existingTransaction.getTransStatus()){
            case SUCCESS :
                responseVO.setStatusCode(HttpStatus.CREATED.value());
                responseVO.setMsg("Amount is transfer successfully! (Replayed Entry)");
                responseVO.setResult(existingTransaction);
                return new ResponseEntity<>(responseVO,HttpStatus.CREATED);

            case FAILED:
                responseVO.setStatusCode(HttpStatus.INTERNAL_SERVER_ERROR.value());
                responseVO.setMsg("Amount is failed to transfer! (Replayed Entry)");
                responseVO.setResult(existingTransaction);
                return new ResponseEntity<>(responseVO,HttpStatus.INTERNAL_SERVER_ERROR);

            case SUSPENDED:
                responseVO.setStatusCode(HttpStatus.ACCEPTED.value());
                responseVO.setMsg("Transaction status is uncertain due to a network or server error. It will be reconciled shortly. (Replayed Entry)");
                responseVO.setResult(existingTransaction);
                return new ResponseEntity<>(responseVO,HttpStatus.ACCEPTED);

            case INITIALED:
            default: throw new BadRequestException("A request processing loop is already active for transaction reference: " + existingTransaction.getTransCode());
        }
    }


}
