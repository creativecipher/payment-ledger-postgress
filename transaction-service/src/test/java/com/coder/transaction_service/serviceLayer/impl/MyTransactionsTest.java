package com.coder.transaction_service.serviceLayer.impl;

import com.coder.transaction_service.controller.TransactionsController;
import com.coder.transaction_service.custom.exceptions.GlobalExceptionHandling;
import com.coder.transaction_service.custom.gateways.AccountServiceGateway;
import com.coder.transaction_service.custom.helper.TransactionInternalOps;
import com.coder.transaction_service.dataLayer.TransactionsRepository;
import com.coder.transaction_service.modelLayer.enums.TransactionStatus;
import com.coder.transaction_service.modelLayer.enums.TransactionType;
import com.coder.transaction_service.modelLayer.model.Transactions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.ResourceAccessException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// What the customer gets without any data or when something is wrong. The queries are tested in MyTransactionsPostgresTest
@ExtendWith(MockitoExtension.class)
class MyTransactionsTest {

    private static final Long CUSTOMER = 7L;

    @Mock private TransactionsRepository transactionsRepository;
    @Mock private AccountServiceGateway accountServiceGateway;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders
                .standaloneSetup(new TransactionsController(new TransactionsServiceImpl(transactionsRepository,
                        accountServiceGateway, new TransactionInternalOps(transactionsRepository))))
                .setControllerAdvice(new GlobalExceptionHandling())
                .build();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/trans/my-transactions", "/trans/my-status-counts"})
    void refusesWhenNobodyIsLoggedIn(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isBadRequest());
        verifyNoInteractions(accountServiceGateway, transactionsRepository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"page=0", "size=101", "status=ABC", "sortBy=password", "minAmount=x", "toDate=2026-13-01"})
    void refusesWrongFiltersAndNamesThem(String filter) throws Exception {
        mvc.perform(get("/trans/my-transactions?" + filter).header("X-Auth-Customer-Id", CUSTOMER))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid value for " + filter.split("=")[0] + "."));
        verifyNoInteractions(accountServiceGateway, transactionsRepository);
    }

    @Test
    void aCustomerWithoutAccountsHasNoTransactions() throws Exception {
        when(accountServiceGateway.getCustomerAccountIds(CUSTOMER)).thenReturn(Set.of());

        mvc.perform(get("/trans/my-transactions").header("X-Auth-Customer-Id", CUSTOMER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.items").isEmpty())
                .andExpect(jsonPath("$.result.total").value(0));
        mvc.perform(get("/trans/my-status-counts").header("X-Auth-Customer-Id", CUSTOMER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.SUCCESS").value(0))
                .andExpect(jsonPath("$.result.FAILED").value(0));
        verifyNoInteractions(transactionsRepository);
    }

    // account 1 pays account 2
    @ParameterizedTest
    @CsvSource({
            "1,SUCCESS,200", "1,FAILED,200", "1,SUSPENDED,200",
            "2,SUCCESS,200", "2,FAILED,404", "2,SUSPENDED,404",
            "3,SUCCESS,404", "3,FAILED,404"})
    void showsAPaymentToItsSenderAndOnceItSucceededToItsReceiver(Long account, TransactionStatus status, int expected) throws Exception {
        when(transactionsRepository.findByTransCode("T-1")).thenReturn(Optional.of(payment(status)));
        when(accountServiceGateway.getCustomerAccountIds(CUSTOMER)).thenReturn(Set.of(account));

        mvc.perform(get("/trans/transCode/T-1").header("X-Auth-Customer-Id", CUSTOMER))
                .andExpect(status().is(expected))
                .andExpect(expected == 200
                        ? jsonPath("$.result.transCode").value("T-1")
                        : jsonPath("$.result").value(nullValue()));
    }

    @Test
    void showsNoPaymentWhenNobodyIsLoggedIn() throws Exception {
        when(transactionsRepository.findByTransCode("T-1")).thenReturn(Optional.of(payment(TransactionStatus.SUCCESS)));

        mvc.perform(get("/trans/transCode/T-1")).andExpect(status().isBadRequest());
    }

    // "not found" would tell the app that the payment was never made and can be sent again
    @Test
    void anOutageNeverLooksLikeAnUnknownPayment() throws Exception {
        when(transactionsRepository.findByTransCode("T-1")).thenReturn(Optional.of(payment(TransactionStatus.SUSPENDED)));
        when(accountServiceGateway.getCustomerAccountIds(CUSTOMER)).thenThrow(new ResourceAccessException("timed out"));

        mvc.perform(get("/trans/transCode/T-1").header("X-Auth-Customer-Id", CUSTOMER))
                .andExpect(status().isInternalServerError());
    }

    private static Transactions payment(TransactionStatus status) {
        return new Transactions(1L, "T-1", 1L, 2L, new BigDecimal("10.00"), status, TransactionType.TRANSFER, LocalDateTime.now());
    }

    @Test
    void anOutageIsAnErrorAndNotAnEmptyList() throws Exception {
        when(accountServiceGateway.getCustomerAccountIds(CUSTOMER)).thenThrow(new ResourceAccessException("timed out"));

        mvc.perform(get("/trans/my-transactions").header("X-Auth-Customer-Id", CUSTOMER))
                .andExpect(status().isInternalServerError());
    }
}
