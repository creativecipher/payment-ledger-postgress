package com.coder.transaction_service.custom.customShedulers;

import com.coder.transaction_service.custom.ResponseVO;
import com.coder.transaction_service.custom.exceptions.RemoteInfrastructureException;
import com.coder.transaction_service.custom.gateways.AccountServiceGateway;
import com.coder.transaction_service.custom.helper.TransactionInternalOps;
import com.coder.transaction_service.dataLayer.TransactionsRepository;
import com.coder.transaction_service.modelLayer.enums.TransactionStatus;
import com.coder.transaction_service.modelLayer.enums.TransactionType;
import com.coder.transaction_service.modelLayer.model.Transactions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransactionReconciliationShedulerTest {

    @Mock private TransactionsRepository transactionsRepository;
    @Mock private AccountServiceGateway accountServiceGateway;
    @Mock private TransactionInternalOps transactionInternalOps;

    @InjectMocks private TransactionReconciliationSheduler recoveryJob;

    @Captor private ArgumentCaptor<List<TransactionStatus>> statuses;
    @Captor private ArgumentCaptor<LocalDateTime> olderThan;

    @Test
    void settlesEachTransactionByWhatAccountServiceConfirms() {
        stranded("MOVED", "NOT-MOVED");
        accountServiceConfirms(HttpStatus.OK, Set.of("MOVED"));

        recoveryJob.reconcileRecentTransaction();

        verify(transactionInternalOps).updateBatchToSuccess(Set.of("MOVED"));
        verify(transactionInternalOps).updateBatchToFailed(Set.of("NOT-MOVED"));
    }

    @Test
    void marksNothingFailedWhenAllWereConfirmed() {
        stranded("MOVED");
        accountServiceConfirms(HttpStatus.OK, Set.of("MOVED"));

        recoveryJob.reconcileRecentTransaction();

        verify(transactionInternalOps).updateBatchToSuccess(Set.of("MOVED"));
        verify(transactionInternalOps, never()).updateBatchToFailed(anySet());
    }

    @Test
    void marksNothingSuccessfulWhenNoneWereConfirmed() {
        stranded("NOT-MOVED");
        accountServiceConfirms(HttpStatus.OK, Set.of());

        recoveryJob.reconcileRecentTransaction();

        verify(transactionInternalOps, never()).updateBatchToSuccess(anySet());
        verify(transactionInternalOps).updateBatchToFailed(Set.of("NOT-MOVED"));
    }

    @Test
    void changesNothingWhileAccountServiceIsDown() {
        stranded("UNKNOWN");
        when(accountServiceGateway.settleTransfers(anyList()))
                .thenThrow(new RemoteInfrastructureException("timed out", ""));

        recoveryJob.reconcileRecentTransaction();

        verifyNoInteractions(transactionInternalOps);
    }

    @Test
    void changesNothingWhenAccountServiceDoesNotAnswerOk() {
        stranded("UNKNOWN");
        accountServiceConfirms(HttpStatus.BAD_REQUEST, null);

        recoveryJob.reconcileRecentTransaction();

        verifyNoInteractions(transactionInternalOps);
    }

    @Test
    void doesNotCallAccountServiceWhenNothingIsStranded() {
        stranded();

        recoveryJob.reconcileRecentTransaction();

        verifyNoInteractions(accountServiceGateway, transactionInternalOps);
    }

    @Test
    void onlyLooksAtUnfinishedTransactionsOlderThan30Seconds() {
        stranded();

        recoveryJob.reconcileRecentTransaction();

        verify(transactionsRepository).findByTransStatusAndTransCreatedAt(statuses.capture(), olderThan.capture());
        assertThat(statuses.getValue()).containsExactlyInAnyOrder(TransactionStatus.INITIALED, TransactionStatus.SUSPENDED);
        assertThat(olderThan.getValue()).isCloseTo(LocalDateTime.now().minusSeconds(30), within(5, ChronoUnit.SECONDS));
    }

    private void stranded(String... transCodes) {
        when(transactionsRepository.findByTransStatusAndTransCreatedAt(any(), any())).thenReturn(Stream.of(transCodes)
                .map(transCode -> new Transactions(1L, transCode, 1L, 2L, new BigDecimal("10.00"),
                        TransactionStatus.SUSPENDED, TransactionType.TRANSFER, LocalDateTime.now()))
                .toList());
    }

    private void accountServiceConfirms(HttpStatus status, Set<String> transCodes) {
        ResponseVO<Set<String>> body = new ResponseVO<>();
        body.setStatusCode(status.value());
        body.setResult(transCodes);
        when(accountServiceGateway.settleTransfers(anyList())).thenReturn(new ResponseEntity<>(body, status));
    }
}
