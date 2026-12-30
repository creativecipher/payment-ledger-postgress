package com.coder.account_service.serviceLayer.impl;

import com.coder.account_service.controllerLayer.LedgerController;
import com.coder.account_service.custom.exceptions.GlobalExceptionHandler;
import com.coder.account_service.entityLayer.enums.EntryType;
import com.coder.account_service.repository.AccountRepository;
import com.coder.account_service.repository.LedgerAuditRepository;
import com.coder.account_service.repository.LedgerAuditRepository.MonthlyTotal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.projection.SpelAwareProxyProjectionFactory;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Who may read what, and how the monthly totals are put together. The queries are tested in LedgerPostgresTest
@ExtendWith(MockitoExtension.class)
class LedgerServiceImplTest {

    private static final Long CUSTOMER = 7L;

    @Mock private AccountRepository accountRepository;
    @Mock private LedgerAuditRepository ledgerAuditRepository;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders
                .standaloneSetup(new LedgerController(new LedgerServiceImpl(accountRepository, ledgerAuditRepository)))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        lenient().when(accountRepository.existsByAccountIdAndCustomerId(1L, CUSTOMER)).thenReturn(true);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/account/2/ledger", "/account/2/summary"})
    void refusesAnAccountOfSomeoneElse(String path) throws Exception {
        mvc.perform(get(path).header("X-Auth-Customer-Id", CUSTOMER)).andExpect(status().isForbidden());
        verifyNoInteractions(ledgerAuditRepository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/account/1/ledger", "/account/1/summary"})
    void refusesWhenNobodyIsLoggedIn(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isForbidden());
        verifyNoInteractions(ledgerAuditRepository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"page=0", "size=0", "size=101", "entryType=ABC", "fromDate=yesterday"})
    void refusesWrongFilters(String filter) throws Exception {
        mvc.perform(get("/account/1/ledger?" + filter).header("X-Auth-Customer-Id", CUSTOMER))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(ledgerAuditRepository);
    }

    @Test
    void addsUpAllMonthsButListsOnlyTheLastSix() throws Exception {
        YearMonth now = YearMonth.now();
        when(ledgerAuditRepository.findMonthlyTotals(1L)).thenReturn(List.of(
                total(now, EntryType.DEBIT, "10.25", 2),
                total(now, EntryType.CREDIT, "5.00", 1),
                total(now.minusMonths(5), EntryType.CREDIT, "1.00", 1),
                total(now.minusMonths(12), EntryType.CREDIT, "100.00", 3)));

        mvc.perform(get("/account/1/summary").header("X-Auth-Customer-Id", CUSTOMER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.totalCredits").value(106.00))
                .andExpect(jsonPath("$.result.totalDebits").value(10.25))
                .andExpect(jsonPath("$.result.totalTransactions").value(7))
                .andExpect(jsonPath("$.result.monthly.length()").value(6))
                .andExpect(jsonPath("$.result.monthly[0].month").value(now.minusMonths(5).toString()))
                .andExpect(jsonPath("$.result.monthly[0].credits").value(1.00))
                .andExpect(jsonPath("$.result.monthly[1].credits").value(0))
                .andExpect(jsonPath("$.result.monthly[5].month").value(now.toString()))
                .andExpect(jsonPath("$.result.monthly[5].credits").value(5.00))
                .andExpect(jsonPath("$.result.monthly[5].debits").value(10.25));
    }

    private static MonthlyTotal total(YearMonth month, EntryType type, String amount, long entries) {
        return new SpelAwareProxyProjectionFactory().createProjection(MonthlyTotal.class, Map.of(
                "entryYear", month.getYear(), "entryMonth", month.getMonthValue(), "entryType", type,
                "total", new BigDecimal(amount), "entries", entries));
    }
}
