package com.coder.account_service.serviceLayer.impl;

import com.coder.account_service.custom.ResponseVO;
import com.coder.account_service.custom.exceptions.BadRequestException;
import com.coder.account_service.custom.exceptions.ForbiddenException;
import com.coder.account_service.custom.exceptions.ResourceNotFoundException;
import com.coder.account_service.entityLayer.CustomerServiceModel.CustomerDetails;
import com.coder.account_service.entityLayer.enums.AccountStatus;
import com.coder.account_service.entityLayer.enums.EntryType;
import com.coder.account_service.entityLayer.model.BankDetails;
import com.coder.account_service.entityLayer.model.CustomerAccount;
import com.coder.account_service.entityLayer.model.LedgerAudit;
import com.coder.account_service.entityLayer.model.ProcessedTransaction;
import com.coder.account_service.dto.reqDto.AccountCreationRequest;
import com.coder.account_service.dto.reqDto.AmountTransferReqDto;
import com.coder.account_service.dto.resDto.AccountResponse;
import com.coder.account_service.repository.AccountRepository;
import com.coder.account_service.repository.BankRepository;
import com.coder.account_service.repository.LedgerAuditRepository;
import com.coder.account_service.repository.ProcessedTransactionRepository;
import com.coder.account_service.serviceLayer.AccountService;
//import io.github.cdimascio.dotenv.Dotenv;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AccountServiceImpl implements AccountService {

    private final AccountRepository accountRepository;

    private final BankRepository bankRepository;

    private final RestTemplate restTemplate;

    private final ProcessedTransactionRepository processedTransactionRepository;

    private final LedgerAuditRepository ledgerAuditRepository;

    private final Logger logger = LoggerFactory.getLogger(AccountServiceImpl.class);

    // @Value cannot inject into static field
    // Spring Dependency Injection container injects values into instance fields when instantiating the bean component
    // Static fields belong to the class object itself rather than a specific bean instance managed by Spring

    // fetch the details from .env file
//    private final Dotenv dotenv = Dotenv.load();
//
//
//    private String CUSTOMER_DETAILS_URL  = dotenv.get("CUSTOMER_DETAILS_URL");
//
//    private BigDecimal MAX_LIMIT_TRANSFER = BigDecimal.valueOf(Long.parseLong(dotenv.get("MAX_LIMIT_TRANSFER")));

    @Value("${CUSTOMER_DETAILS_URL}")
    private String CUSTOMER_DETAILS_URL ;// = dotenv.get("CUSTOMER_DETAILS_URL");

    @Value("${MAX_LIMIT_TRANSFER}")
    private BigDecimal MAX_LIMIT_TRANSFER ;//= BigDecimal.valueOf(Long.parseLong(dotenv.get("MAX_LIMIT_TRANSFER")));

    // balance of every new account, 0 unless OPENING_BALANCE is set
    @Value("${OPENING_BALANCE:0}")
    private BigDecimal OPENING_BALANCE;


    @Override
    public ResponseEntity createAccount(AccountCreationRequest req, Long customerId) {

        if(req==null) throw new RuntimeException("Request Body Not Found");

        // an account can only be opened by the logged-in customer, for themselves
        if(customerId==null){
            throw new ForbiddenException("Please log in again to open an account.");
        }
        if(!customerId.equals(req.getCustomerId())){
            throw new ForbiddenException("You can only open an account for yourself.");
        }

        CustomerDetails customerDetails = null;

//        try {
//            // The below line of code can throw java.lang.ClassCastException
//            ResponseEntity response = restTemplate.getForEntity(
//                    CUSTOMER_DETAILS_URL+req.getCustomerId(),
//                    ResponseEntity.class
//            );
//            if(response.getStatusCode().is2xxSuccessful()){
//                ResponseVO res = (ResponseVO) response.getBody();
//                if(res.getStatusCode()== HttpStatus.OK.value()){
//                    customerDetails = (CustomerDetails) res.getResult();
//                }else{
//                    logger.error("Error occur while fetching customer details as "+res.getMsg());
//                    ResponseVO responseVO = new ResponseVO();
//                    responseVO.setStatusCode(HttpStatus.NOT_FOUND.value());
//                    responseVO.setMsg("Error occur while fetching customer details as "+res.getMsg());
//                    return new ResponseEntity<>(responseVO,HttpStatus.NOT_FOUND);
//                }
//            }else{
//                logger.error("Error occur while fetching customer details with status code as "+response.getStatusCode());
//                ResponseVO responseVO = new ResponseVO();
//                responseVO.setStatusCode(response.getStatusCode().value());
//                responseVO.setMsg("Error occur while fetching customer details with status code as "+response.getStatusCode());
//                return new ResponseEntity<>(responseVO,HttpStatus.NOT_FOUND);
//            }
//        }catch (Exception e){
//            logger.error("Error occur while fetching customer details with status code as "+e.getMessage());
//            ResponseVO responseVO = new ResponseVO();
//            responseVO.setStatusCode(HttpStatus.INTERNAL_SERVER_ERROR.value());
//            responseVO.setMsg("Error occur while fetching customer details as "+e.getMessage());
//            return new ResponseEntity<>(responseVO,HttpStatus.INTERNAL_SERVER_ERROR);
//        }
        // To avoid the the issues with above approach and to make it industry-standard use ParameterizedTypeReference
        try{
            // 1. Use exchange() with ParameterizedTypeRefence to preserve the <CustomerDetails> generic type
            ResponseEntity<ResponseVO<CustomerDetails>> response = restTemplate.exchange(
                    CUSTOMER_DETAILS_URL + req.getCustomerId(),
                    HttpMethod.GET,
                    null,
                    new ParameterizedTypeReference<ResponseVO<CustomerDetails>>() {}
            );
            if(response.getStatusCode().is2xxSuccessful() && response.getBody()!=null){
                ResponseVO<CustomerDetails> res = response.getBody();
                if(res.getStatusCode()==HttpStatus.OK.value()){
                    // No type casting needed here anymore
                    customerDetails = res.getResult();
                }else{
                    logger.error("Error occurred while fetching customer details: {}", res.getMsg());
                    throw new ResourceNotFoundException("Error occured while fetching customer details with response as "+res.getMsg());
                }
            }else{
                logger.error("Error occured with status code : "+response.getStatusCode());
                throw new ResourceNotFoundException("Error occured while fetching customer details with status code "+response.getStatusCode());
            }
        }catch (ResourceNotFoundException e){
            logger.error("Resource not found exception occurred : ",e);
          //  throw new ResourceNotFoundException("Error occured while fetching customer details ");
            throw e;
        }catch (Exception e){
            logger.error("Exception occurred while fetching customer details: ",e);
            throw new RuntimeException("Exception occurred while fetching customer details");
        }
        if(customerDetails==null){
            logger.error("Customer details payload is missing or null for the request! ");
            throw new ResourceNotFoundException("Customer Details not found!");
        }
        CustomerAccount customerAccount = new CustomerAccount();
        customerAccount.setCustomerId(customerDetails.getCustomerId());

        if(req.getBankId()==null) throw new BadRequestException("To fetch the bank details the bank Id is required in request body");
        BankDetails bankDetails = bankRepository.findById(req.getBankId()).orElseThrow(() -> new ResourceNotFoundException("Bank details not found with id "+req.getBankId()));
        customerAccount.setBankDetails(bankDetails);

        customerAccount.setAccountType(req.getAccountType());

        customerAccount.setBalance(OPENING_BALANCE);

        // set initial status as active
        customerAccount.setAccountStatus(AccountStatus.ACTIVE);

        customerAccount = accountRepository.save(customerAccount);

        logger.info("Customer Account added successfully! with id "+customerAccount.getAccountId());
        ResponseVO res = new ResponseVO();
        res.setStatusCode(HttpStatus.CREATED.value());
        res.setMsg("Customer Account added successfully! with id "+customerAccount.getAccountId());
        res.setResult(req);
        return new ResponseEntity<>(res,HttpStatus.CREATED);
    }

    @Override
    public ResponseEntity<ResponseVO<List<AccountResponse>>> getMyAccounts(Long customerId) {

        if(customerId==null){
            throw new ForbiddenException("Please log in again to see your accounts.");
        }

        List<AccountResponse> accounts = accountRepository.findByCustomerIdOrderByAccountId(customerId)
                .stream()
                .map(account -> AccountResponse
                        .builder()
                        .accountId(account.getAccountId())
                        .accountType(account.getAccountType())
                        .accountStatus(account.getAccountStatus())
                        .balance(account.getBalance())
                        .bankName(account.getBankDetails().getBankName())
                        .build())
                .toList();

        ResponseVO<List<AccountResponse>> res = new ResponseVO<>();
        res.setStatusCode(HttpStatus.OK.value());
        res.setMsg("Accounts found: "+accounts.size());
        res.setResult(accounts);
        return new ResponseEntity<>(res,HttpStatus.OK);
    }

//    private CustomerAccount getById(Long accId){
//        if(accId==null) throw new BadRequestException("To fetch the customer account the account Id is required in request body");
//        CustomerAccount customerAccount = accountRepository.findById(accId).orElseThrow(() -> new ResourceNotFoundException("Customer Account not found with id "+accId));
//        if(customerAccount==null) throw new ResourceNotFoundException("Customer Account not found with id "+accId);
//        return customerAccount;
//    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ResponseEntity<ResponseVO<Boolean>> transferAmount(AmountTransferReqDto req, Long customerId){

        if(customerId==null){
            throw new ForbiddenException("Please log in again to transfer money.");
        }

        validateTransferAmountRequest(req);

        // Records the transaction code. If the code is already used, nothing is inserted and 0 is returned,
        // so the DB transaction stays usable and a repeated request gets a proper answer
        String transCode = req.getTransCode().trim();
        int inserted = processedTransactionRepository.insertIfNew(
                req.getFromAccount(), req.getToAccount(), transCode, req.getAmount(), LocalDateTime.now());
        if(inserted==0){
            return replayProcessedTransfer(req, transCode);
        }

        // deadlock prevention via ordered locking
        Long firstId = Math.min(req.getFromAccount(), req.getToAccount());
        Long secondId = Math.max(req.getFromAccount(), req.getToAccount());

        // Pessistement locking block
        // row is lock , and other transaction for same row is wait until the current transaction is commit or roll back
        // handle the situation where two trasaction hit the same row at same time(e.g. at same second)
        Optional<CustomerAccount> firstAccount = accountRepository.findByIdForUpdate(firstId);
        if(firstAccount.isEmpty()){
            throw new ResourceNotFoundException("Customer Account not found with id "+firstId);
        }

        Optional<CustomerAccount> secondAccount = accountRepository.findByIdForUpdate(secondId);
        if(secondAccount.isEmpty()){
            throw new ResourceNotFoundException("Customer Account not found with id "+secondId);
        }

        CustomerAccount fromCustomerAccount = firstId.equals(req.getFromAccount())? firstAccount.get() : secondAccount.get();
        CustomerAccount toCustomerAccount = secondId.equals(req.getToAccount())?secondAccount.get() : firstAccount.get();

        // money can only be sent by the customer who owns the source account
        if(!customerId.equals(fromCustomerAccount.getCustomerId())){
            throw new ForbiddenException("You can only transfer money from your own account.");
        }

        if(fromCustomerAccount.getAccountStatus() != AccountStatus.ACTIVE){
            throw new BadRequestException("Source account is not ACTIVE. Current Status: "+fromCustomerAccount.getAccountStatus());
        }

        if(toCustomerAccount.getAccountStatus() != AccountStatus.ACTIVE){
            throw new BadRequestException("Destination account is not ACTIVE.");
        }

        BigDecimal fromAccountBalance = fromCustomerAccount.getBalance();
        if(fromAccountBalance.compareTo(req.getAmount()) < 0){
            throw new BadRequestException("Account has Insufficient balance for transfer!");
        }

        // destination account balance
        BigDecimal toAccountBalance = toCustomerAccount.getBalance();

        fromCustomerAccount.setBalance(fromAccountBalance.subtract(req.getAmount()));

        toCustomerAccount.setBalance(toCustomerAccount.getBalance().add(req.getAmount()));

        accountRepository.save(fromCustomerAccount);
        accountRepository.save(toCustomerAccount);

        // DEBIT (DR) -> Decrease a liability / decrease customer account balance
        // Money leaving fromCustomerAccount
        LedgerAudit ledgerAuditDebit = LedgerAudit
                .builder()
                .accountId(fromCustomerAccount.getAccountId())
                .transCode(req.getTransCode().trim())
                .entryType(EntryType.DEBIT)
                .amount(req.getAmount())
                .balanceBefore(fromAccountBalance)
                .balanceAfter(fromCustomerAccount.getBalance())
                .build();

        // CREDIT (CR) -> Increases a liability / increase customer account balance
        // Money entering toCustomerAccount
        LedgerAudit ledgerAuditCredit = LedgerAudit
                .builder()
                .accountId(toCustomerAccount.getAccountId())
                .transCode(req.getTransCode().trim())
                .entryType(EntryType.CREDIT)
                .amount(req.getAmount())
                .balanceBefore(toAccountBalance)
                .balanceAfter(toCustomerAccount.getBalance())
                .build();

        ledgerAuditRepository.saveAll(List.of(ledgerAuditDebit,ledgerAuditCredit));

        logger.info("From Account Id "+fromCustomerAccount.getAccountId()+" "+req.getAmount()+" amount transfer to Account Id "+toCustomerAccount.getAccountId());
        ResponseVO res = new ResponseVO();
        res.setStatusCode(HttpStatus.OK.value());
        res.setMsg("Amount transfer successfully!");
        res.setResult(true);
        return new ResponseEntity<>(res,HttpStatus.OK);
    }

//    @Override
//    public ResponseEntity<ResponseVO<Boolean>> verifyProcessedTransaction(String transCode) {
//
//        Boolean exists = processedTransactionRepository.existsByTransCode(transCode);
//
//        logger.info("ProcessedTransaction present | transCode={} | exists={}",transCode,exists);
//
//        ResponseVO<Boolean> res = new ResponseVO<>();
//        res.setStatusCode(HttpStatus.OK.value());
//        res.setMsg(exists?
//                "Processed Transaction present in account-service."
//                : "Processed Transaction not present in account-service.");
//        res.setResult(exists);
//        return new ResponseEntity<>(res,HttpStatus.OK);
//    }

    @Override
    public ResponseEntity<ResponseVO<Set<String>>> verifyProcessedTransactions(Set<String> transCodes) {
        if(transCodes==null || transCodes.isEmpty()){
            ResponseVO<Set<String>> res = new ResponseVO<>();
            res.setStatusCode(HttpStatus.BAD_REQUEST.value());
            res.setMsg("Input data not found");
            res.setResult(null);
            return new ResponseEntity<>(res,HttpStatus.BAD_REQUEST);
        }
        Optional<Set<String>> existingTransCodesOpt = processedTransactionRepository.findByTransCodes(transCodes);
        Set<String> existingTransCodes = existingTransCodesOpt.orElse(new HashSet<>());

        ResponseVO<Set<String>> res = new ResponseVO<>();
        res.setStatusCode(HttpStatus.OK.value());
        res.setMsg("Successfully fetched existing processed transactions.");
        res.setResult(existingTransCodes);
        return new ResponseEntity<>(res,HttpStatus.OK);
    }

    // Gives the final answer for transfers without a known result. Codes whose money did not move are closed first,
    // so they can never move money later. Returns the codes whose money moved.
    // Not @Transactional: each code is saved on its own, so one that is still running does not undo the others
    @Override
    public ResponseEntity<ResponseVO<Set<String>>> settleTransfers(List<AmountTransferReqDto> transfers) {
        for(AmountTransferReqDto transfer : transfers){
            int closed = processedTransactionRepository.cancelIfNew(transfer.getFromAccount(), transfer.getToAccount(),
                    transfer.getTransCode(), transfer.getAmount(), LocalDateTime.now());
            if(closed==1){
                logger.info("Transfer closed before any money moved. transCode: {}", transfer.getTransCode());
            }
        }
        return verifyProcessedTransactions(transfers.stream().map(AmountTransferReqDto::getTransCode).collect(Collectors.toSet()));
    }

    // the code was used before: answer "already processed" only when it was for this same transfer
    private ResponseEntity<ResponseVO<Boolean>> replayProcessedTransfer(AmountTransferReqDto req, String transCode){
        ProcessedTransaction processed = processedTransactionRepository.findByTransCode(transCode)
                .orElseThrow(() -> new IllegalStateException("Processed transaction missing for code: "+transCode));

        boolean sameTransfer = processed.getFromAccount().equals(req.getFromAccount())
                && processed.getToAccount().equals(req.getToAccount())
                && processed.getAmount().compareTo(req.getAmount())==0;
        if(!sameTransfer){
            throw new BadRequestException("Transaction code is already used for a different transfer.");
        }

        if(processed.isCancelled()){
            throw new BadRequestException("This transfer took too long and was cancelled. No money was moved.");
        }

        logger.info("Transfer already processed for transCode: {}. Money is not moved again.", transCode);
        ResponseVO<Boolean> playbackRes = new ResponseVO<>();
        playbackRes.setMsg("Amount transfer already processed successfully! (Idempotent Playback)");
        playbackRes.setStatusCode(HttpStatus.OK.value());
        playbackRes.setResult(true);
        return new ResponseEntity<>(playbackRes,HttpStatus.OK);
    }

    private void validateTransferAmountRequest(AmountTransferReqDto req){
        if (req == null) {
            throw new BadRequestException("Request body cannot be null.");
        }
        if (req.getTransCode() == null || req.getTransCode().trim().isEmpty()) {
            throw new BadRequestException("Transaction code is required for transfer processing.");
        }
        if(Objects.equals(req.getFromAccount(), req.getToAccount())){
            throw new BadRequestException("Cannot transfer amount to same account!");
        }
        if (req.getAmount() == null || req.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("Invalid transfer amount provided.");
        }
        // balances are stored with 2 decimals, a smaller part would be rounded and change the total money
        if (req.getAmount().stripTrailingZeros().scale() > 2) {
            throw new BadRequestException("Transfer amount can have at most 2 decimal places.");
        }
//        if (req.getAmount().compareTo(BigDecimal.valueOf(50000d)) > 0) {
//            throw new BadRequestException("Transfer amount limit exceed!");
//        }
        if (req.getAmount().compareTo(MAX_LIMIT_TRANSFER) > 0) {
            throw new BadRequestException("Transfer amount limit exceed!");
        }
    }

//    private ResponseEntity<ResponseVO<Transactions>> verifyTransactionExist(Transactions existingTransaction){
//        ResponseVO<Transactions> responseVO = new ResponseVO<>();
//        switch(existingTransaction.getTransStatus()){
//            case SUCCESS :
//                responseVO.setStatusCode(HttpStatus.CREATED.value());
//                responseVO.setMsg("Amount is transfer successfully! (Replayed Entry)");
//                responseVO.setResult(existingTransaction);
//                return new ResponseEntity<>(responseVO,HttpStatus.CREATED);
//
//            case FAILED:
//                responseVO.setStatusCode(HttpStatus.INTERNAL_SERVER_ERROR.value());
//                responseVO.setMsg("Amount is failed to transfer! (Replayed Entry)");
//                responseVO.setResult(existingTransaction);
//                return new ResponseEntity<>(responseVO,HttpStatus.INTERNAL_SERVER_ERROR);
//
//            case SUSPENDED:
//                responseVO.setStatusCode(HttpStatus.ACCEPTED.value());
//                responseVO.setMsg("Transaction status is uncertain due to a network or server error. It will be reconciled shortly. (Replayed Entry)");
//                responseVO.setResult(existingTransaction);
//                return new ResponseEntity<>(responseVO,HttpStatus.ACCEPTED);
//
//            case INITIALED:
//            default: throw new BadRequestException("A request processing loop is already active for transaction reference: " + existingTransaction.getTransCode());
//        }
//    }
}
