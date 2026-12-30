package com.coder.transaction_service.serviceLayer.impl;

import com.coder.transaction_service.custom.ResponseVO;
import com.coder.transaction_service.custom.exceptions.BadRequestException;
import com.coder.transaction_service.custom.exceptions.RemoteInfrastructureException;
import com.coder.transaction_service.custom.gateways.AccountServiceGateway;
import com.coder.transaction_service.custom.helper.TransactionInternalOps;
import com.coder.transaction_service.dataLayer.TransactionsRepository;
import com.coder.transaction_service.dto.reDto.AmountTransferReqDto;
import com.coder.transaction_service.dto.reDto.TransactionsRequest;
import com.coder.transaction_service.modelLayer.enums.TransactionStatus;
import com.coder.transaction_service.modelLayer.model.Transactions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpClientErrorException;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransactionsServiceImplTest {

    private static final Long CUSTOMER = 7L;

    @Mock private TransactionsRepository transactionsRepository;
    @Mock private AccountServiceGateway accountServiceGateway;

    private TransactionsServiceImpl transactionsService;

    // the one row the fake repository holds, as it looks after the last save
    private Transactions savedRow;

    @BeforeEach
    void setUp() {
        transactionsService = new TransactionsServiceImpl(transactionsRepository, accountServiceGateway,
                new TransactionInternalOps(transactionsRepository));

        lenient().when(transactionsRepository.save(any())).thenAnswer(call -> {
            savedRow = call.getArgument(0);
            savedRow.setTrasId(1L);
            return savedRow;
        });
        lenient().when(transactionsRepository.findById(1L)).thenAnswer(call -> Optional.ofNullable(savedRow));
        lenient().when(transactionsRepository.findByTransCode(any())).thenAnswer(call -> Optional.ofNullable(savedRow));
    }

    @Test
    void marksTheTransactionSuccessfulWhenTheMoneyMoved() {
        accountServiceAnswers(HttpStatus.OK, true, "done");

        ResponseEntity<ResponseVO<Transactions>> response = transactionsService.createTransaction(request("250.50"), CUSTOMER);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(savedRow.getTransStatus()).isEqualTo(TransactionStatus.SUCCESS);
    }

    @Test
    void sendsTheTransferWithTheLoggedInCustomer() {
        accountServiceAnswers(HttpStatus.OK, true, "done");

        transactionsService.createTransaction(request("250.50"), CUSTOMER);

        ArgumentCaptor<AmountTransferReqDto> sent = ArgumentCaptor.forClass(AmountTransferReqDto.class);
        verify(accountServiceGateway).executeRemoteTransfer(sent.capture(), eq(CUSTOMER));
        assertThat(sent.getValue().getTransCode()).isEqualTo("T-1");
        assertThat(sent.getValue().getFromAccount()).isEqualTo(1L);
        assertThat(sent.getValue().getToAccount()).isEqualTo(2L);
        assertThat(sent.getValue().getAmount()).isEqualByComparingTo("250.50");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " "})
    void refusesAPaymentWithoutATransactionCode(String transCode) {
        TransactionsRequest req = request("10.00");
        req.setTransCode(transCode);

        assertThatThrownBy(() -> transactionsService.createTransaction(req, CUSTOMER))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Transaction code is required.");
        verifyNoInteractions(accountServiceGateway);
        verify(transactionsRepository, never()).save(any());
    }

    @Test
    void aRefusedTransferIsMarkedFailedAndShowsTheRealReason() {
        HttpClientErrorException refusal = HttpClientErrorException.create(HttpStatus.BAD_REQUEST, "Bad Request",
                HttpHeaders.EMPTY, new byte[0], StandardCharsets.UTF_8);
        refusal.setBodyConvertFunction(type -> Map.of("message", "Account has Insufficient balance for transfer!"));
        when(accountServiceGateway.executeRemoteTransfer(any(), any())).thenThrow(refusal);

        assertThatThrownBy(() -> transactionsService.createTransaction(request("10.00"), CUSTOMER))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Account has Insufficient balance for transfer!");
        assertThat(savedRow.getTransStatus()).isEqualTo(TransactionStatus.FAILED);
    }

    @Test
    void aNegativeAnswerFromAccountServiceIsMarkedFailed() {
        accountServiceAnswers(HttpStatus.OK, false, "not moved");

        ResponseEntity<ResponseVO<Transactions>> response = transactionsService.createTransaction(request("10.00"), CUSTOMER);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(savedRow.getTransStatus()).isEqualTo(TransactionStatus.FAILED);
    }

    @Test
    void anOutageLeavesTheTransactionSuspendedForTheRecoveryJob() {
        when(accountServiceGateway.executeRemoteTransfer(any(), any()))
                .thenThrow(new RemoteInfrastructureException("timed out", "T-1"));

        assertThatThrownBy(() -> transactionsService.createTransaction(request("10.00"), CUSTOMER))
                .isInstanceOf(RemoteInfrastructureException.class);
        assertThat(savedRow.getTransStatus()).isEqualTo(TransactionStatus.SUSPENDED);
    }

    @Test
    void anUnexpectedErrorIsNeverReportedAsFailedOrSuccessful() {
        when(accountServiceGateway.executeRemoteTransfer(any(), any())).thenThrow(new IllegalStateException("unreadable answer"));

        ResponseEntity<ResponseVO<Transactions>> response = transactionsService.createTransaction(request("10.00"), CUSTOMER);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(savedRow.getTransStatus()).isEqualTo(TransactionStatus.SUSPENDED);
    }

    @ParameterizedTest
    @CsvSource({"SUCCESS,201", "SUSPENDED,202", "FAILED,500"})
    void repeatingATransactionCodeDoesNotSendTheMoneyAgain(TransactionStatus status, int expectedHttpStatus) {
        savedRow = existingRow(status);
        when(accountServiceGateway.getCustomerAccountIds(CUSTOMER)).thenReturn(Set.of(1L));

        // 10.0 is the same amount as 10.00
        ResponseEntity<ResponseVO<Transactions>> response = transactionsService.createTransaction(request("10.0"), CUSTOMER);

        assertThat(response.getStatusCode().value()).isEqualTo(expectedHttpStatus);
        assertThat(response.getBody().getResult()).isSameAs(savedRow);
        verify(accountServiceGateway, never()).executeRemoteTransfer(any(), any());
        verify(transactionsRepository, never()).save(any());
    }

    @Test
    void repeatingATransactionCodeThatIsStillRunningIsRefused() {
        savedRow = existingRow(TransactionStatus.INITIALED);
        when(accountServiceGateway.getCustomerAccountIds(CUSTOMER)).thenReturn(Set.of(1L));

        assertThatThrownBy(() -> transactionsService.createTransaction(request("10.00"), CUSTOMER))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("already active");
        verify(accountServiceGateway, never()).executeRemoteTransfer(any(), any());
    }

    @ParameterizedTest
    @CsvSource({"9,2,10.00", "1,9,10.00", "1,2,10.01"})
    void aUsedCodeIsRefusedForAnotherSenderReceiverOrAmount(Long from, Long to, String amount) {
        savedRow = existingRow(TransactionStatus.SUCCESS);
        TransactionsRequest req = new TransactionsRequest("T-1", from, to, new BigDecimal(amount), "TRANSFER");

        assertUsedCodeIsRefused(req);
    }

    // knows the code and every detail, but the money did not come from one of their accounts
    @Test
    void aUsedCodeIsRefusedForAnotherCustomer() {
        savedRow = existingRow(TransactionStatus.SUCCESS);
        when(accountServiceGateway.getCustomerAccountIds(CUSTOMER)).thenReturn(Set.of(2L, 3L));

        assertUsedCodeIsRefused(request("10.00"));
    }

    private void assertUsedCodeIsRefused(TransactionsRequest req) {
        assertThatThrownBy(() -> transactionsService.createTransaction(req, CUSTOMER))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Transaction code is already used for a different transfer.");
        verify(accountServiceGateway, never()).executeRemoteTransfer(any(), any());
        verify(transactionsRepository, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1"})
    void refusesZeroAndNegativeAmountsBeforeSavingAnything(String amount) {
        assertThatThrownBy(() -> transactionsService.createTransaction(request(amount), CUSTOMER))
                .isInstanceOf(BadRequestException.class);
        verifyNoInteractions(accountServiceGateway, transactionsRepository);
    }

    @Test
    void refusesARequestWithoutAReceiver() {
        TransactionsRequest req = request("10.00");
        req.setToAccount(null);

        assertThatThrownBy(() -> transactionsService.createTransaction(req, CUSTOMER))
                .isInstanceOf(BadRequestException.class);
        verifyNoInteractions(accountServiceGateway, transactionsRepository);
    }

    private void accountServiceAnswers(HttpStatus status, boolean moved, String msg) {
        ResponseVO<Boolean> body = new ResponseVO<>();
        body.setStatusCode(status.value());
        body.setMsg(msg);
        body.setResult(moved);
        when(accountServiceGateway.executeRemoteTransfer(any(), any())).thenReturn(new ResponseEntity<>(body, status));
    }

    private static Transactions existingRow(TransactionStatus status) {
        Transactions row = new Transactions();
        row.setTrasId(1L);
        row.setTransCode("T-1");
        row.setFromAccount(1L);
        row.setToAccount(2L);
        row.setAmount(new BigDecimal("10.00"));
        row.setTransStatus(status);
        return row;
    }

    private static TransactionsRequest request(String amount) {
        return new TransactionsRequest("T-1", 1L, 2L, new BigDecimal(amount), "TRANSFER");
    }
}
