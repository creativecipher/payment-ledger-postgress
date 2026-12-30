package com.coder.account_service.controllerLayer;

import com.coder.account_service.custom.ResponseVO;
import com.coder.account_service.custom.exceptions.ForbiddenException;
import com.coder.account_service.dto.reqDto.AccountCreationRequest;
import com.coder.account_service.dto.reqDto.AmountTransferReqDto;
import com.coder.account_service.dto.resDto.AccountResponse;
import com.coder.account_service.serviceLayer.AccountService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Set;

@RestController
@RequiredArgsConstructor
@CrossOrigin("*")
@RequestMapping("account")
public class AccountController {

    private final AccountService accountService;

    @PostMapping("create-account")
    public ResponseEntity<ResponseVO<?>> createAccount(@RequestBody AccountCreationRequest req,
                                                       @RequestHeader(value = "X-Auth-Customer-Id",required = false) Long customerId){
        return accountService.createAccount(req,customerId);
    }

    // the customer id comes only from the login token, so nobody can ask for another customer's accounts
    @GetMapping("my-accounts")
    public ResponseEntity<ResponseVO<List<AccountResponse>>> getMyAccounts(
            @RequestHeader(value = "X-Auth-Customer-Id",required = false) Long customerId){
        return accountService.getMyAccounts(customerId);
    }

    @PostMapping("transfer-amount")
    public ResponseEntity<ResponseVO<Boolean>> transferAmount(@RequestBody AmountTransferReqDto req,
                                                              @RequestHeader(value = "X-Auth-Customer-Id",required = false) Long customerId){
        return accountService.transferAmount(req,customerId);
    }

//    @GetMapping("verify-transfer/{transCode}")
//    public ResponseEntity<ResponseVO<Boolean>> verifyProcessedTransaction(@PathVariable String transCode){
//        return accountService.verifyProcessedTransaction(transCode);
//    }

    @PostMapping("verify-transfers")
    public ResponseEntity<ResponseVO<Set<String>>> verifyProcessedTransactions(@RequestBody Set<String> transCodes){
        return accountService.verifyProcessedTransactions(transCodes);
    }

    // only for transaction-service. The gateway adds the user id to every request of a customer
    @PostMapping("settle-transfers")
    public ResponseEntity<ResponseVO<Set<String>>> settleTransfers(@RequestBody List<AmountTransferReqDto> transfers,
                                                                   @RequestHeader(value = "X-Auth-User-Id",required = false) String userId){
        if(userId!=null){
            throw new ForbiddenException("This operation is not available to customers.");
        }
        return accountService.settleTransfers(transfers);
    }

}





