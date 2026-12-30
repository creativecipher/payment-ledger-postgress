package com.coder.account_service.serviceLayer.impl;

import com.coder.account_service.dto.reqDto.LedgerSearchRequest;
import com.coder.account_service.dto.resDto.AccountSummaryResponse;
import com.coder.account_service.dto.resDto.PageResponse;
import com.coder.account_service.entityLayer.enums.AccountStatus;
import com.coder.account_service.entityLayer.enums.AccountType;
import com.coder.account_service.entityLayer.enums.EntryType;
import com.coder.account_service.entityLayer.model.BankDetails;
import com.coder.account_service.entityLayer.model.CustomerAccount;
import com.coder.account_service.entityLayer.model.LedgerAudit;
import com.coder.account_service.repository.AccountRepository;
import com.coder.account_service.repository.BankRepository;
import com.coder.account_service.repository.LedgerAuditRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

// Runs the ledger queries on a throw-away Postgres that Docker starts for this class.
// It never touches your local database. Without Docker these tests are skipped, not failed.
@Testcontainers(disabledWithoutDocker = true)
@DataJpaTest(properties = {
        "ACCOUNT_SERVICE_DB_URI=replaced-by-the-container",
        "DB_USER=replaced-by-the-container",
        "DB_PASSWORD=replaced-by-the-container",
        "spring.jpa.show-sql=false"
})
@Import(LedgerServiceImpl.class)
class LedgerPostgresTest {

    private static final Long ANITA = 7L;

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired private LedgerServiceImpl ledgerService;
    @Autowired private AccountRepository accountRepository;
    @Autowired private BankRepository bankRepository;
    @Autowired private LedgerAuditRepository ledgerAuditRepository;

    private final LedgerSearchRequest filters = new LedgerSearchRequest();
    private Long account;

    @BeforeEach
    void entries() {
        BankDetails bank = bankRepository.save(new BankDetails(null, "Test Bank", "Main", "400001"));
        account = accountRepository.save(new CustomerAccount(null, ANITA, bank, AccountType.SAVINGS,
                AccountStatus.ACTIVE, new BigDecimal("80.00"))).getAccountId();

        entry(account, "T-1", EntryType.DEBIT, "30.00", "100.00", "70.00", LocalDateTime.of(2025, 12, 31, 23, 59, 59));
        entry(account, "T-2", EntryType.CREDIT, "20.00", "70.00", "90.00", LocalDateTime.of(2026, 1, 1, 0, 0));
        entry(account, "T-3", EntryType.DEBIT, "10.00", "90.00", "80.00", LocalDateTime.of(2026, 1, 15, 12, 0));
        entry(account + 1, "T-3", EntryType.CREDIT, "10.00", "0.00", "10.00", LocalDateTime.of(2026, 1, 15, 12, 0));
    }

    @Test
    void listsOnlyThisAccountWithTheNewestEntryAndItsBalanceFirst() {
        PageResponse<LedgerAudit> page = search();

        assertThat(page.getItems()).extracting(LedgerAudit::getTransCode).containsExactly("T-3", "T-2", "T-1");
        assertThat(page.getItems().get(0).getBalanceAfter()).isEqualByComparingTo("80.00");
    }

    @Test
    void pagesTheEntries() {
        filters.setSize(2);
        filters.setPage(2);

        PageResponse<LedgerAudit> page = search();

        assertThat(page.getItems()).extracting(LedgerAudit::getTransCode).containsExactly("T-1");
        assertThat(page.getTotal()).isEqualTo(3);
        assertThat(page.getPage()).isEqualTo(2);
        assertThat(page.getPageCount()).isEqualTo(2);
    }

    @Test
    void filtersByEntryType() {
        filters.setEntryType(EntryType.CREDIT);

        assertThat(search().getItems()).extracting(LedgerAudit::getTransCode).containsExactly("T-2");
    }

    @Test
    void includesBothEndsOfTheDateRange() {
        filters.setFromDate(LocalDate.of(2025, 12, 31));
        filters.setToDate(LocalDate.of(2025, 12, 31));
        assertThat(search().getItems()).extracting(LedgerAudit::getTransCode).containsExactly("T-1");

        filters.setFromDate(LocalDate.of(2026, 1, 1));
        filters.setToDate(LocalDate.of(2026, 1, 15));
        assertThat(search().getItems()).extracting(LedgerAudit::getTransCode).containsExactly("T-3", "T-2");
    }

    @Test
    void addsUpTheAccountInTheDatabase() {
        AccountSummaryResponse summary = ledgerService.getSummary(account, ANITA).getBody().getResult();

        assertThat(summary.getTotalCredits()).isEqualByComparingTo("20.00");
        assertThat(summary.getTotalDebits()).isEqualByComparingTo("40.00");
        assertThat(summary.getTotalTransactions()).isEqualTo(3);
        assertThat(ledgerAuditRepository.findMonthlyTotals(account)).hasSize(3);
    }

    private PageResponse<LedgerAudit> search() {
        return ledgerService.getLedger(account, filters, ANITA).getBody().getResult();
    }

    private void entry(Long accountId, String transCode, EntryType type, String amount, String before, String after,
                       LocalDateTime createdAt) {
        ledgerAuditRepository.save(LedgerAudit.builder().accountId(accountId).transCode(transCode).entryType(type)
                .amount(new BigDecimal(amount)).balanceBefore(new BigDecimal(before)).balanceAfter(new BigDecimal(after))
                .ledgerAuditCreatedAt(createdAt).build());
    }
}
