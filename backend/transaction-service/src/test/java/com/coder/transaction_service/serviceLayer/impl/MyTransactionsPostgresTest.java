package com.coder.transaction_service.serviceLayer.impl;

import com.coder.transaction_service.custom.gateways.AccountServiceGateway;
import com.coder.transaction_service.custom.helper.TransactionInternalOps;
import com.coder.transaction_service.dataLayer.TransactionsRepository;
import com.coder.transaction_service.dto.reDto.TransactionSearchRequest;
import com.coder.transaction_service.dto.resDto.PageResponse;
import com.coder.transaction_service.dto.resDto.TransactionResponse;
import com.coder.transaction_service.modelLayer.enums.TransactionDirection;
import com.coder.transaction_service.modelLayer.enums.TransactionStatus;
import com.coder.transaction_service.modelLayer.enums.TransactionType;
import com.coder.transaction_service.modelLayer.model.Transactions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

// Runs the history queries on a throw-away Postgres that Docker starts for this class.
// It never touches your local database. Without Docker these tests are skipped, not failed.
@Testcontainers(disabledWithoutDocker = true)
@DataJpaTest(properties = {
        "TRANSACTION_SERVICE_DB_URI=replaced-by-the-container",
        "DB_USER=replaced-by-the-container",
        "DB_PASSWORD=replaced-by-the-container",
        "ACCOUNT_DETAILS_URL=http://not-used/",
        "spring.jpa.show-sql=false"
})
@Import({TransactionsServiceImpl.class, TransactionInternalOps.class})
class MyTransactionsPostgresTest {

    private static final Long CUSTOMER = 7L;
    private static final Long MINE = 1L;
    private static final Long ALSO_MINE = 2L;
    private static final Long OTHER = 3L;

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired private TransactionsServiceImpl transactionsService;
    @Autowired private TransactionsRepository transactionsRepository;

    @MockitoBean private AccountServiceGateway accountServiceGateway;

    private final TransactionSearchRequest filters = new TransactionSearchRequest();

    @BeforeEach
    void payments() {
        when(accountServiceGateway.getCustomerAccountIds(CUSTOMER)).thenReturn(Set.of(MINE, ALSO_MINE));

        payment("sent", MINE, OTHER, "100.00", TransactionStatus.SUCCESS, LocalDateTime.of(2026, 12, 1, 23, 59, 59));
        payment("received", OTHER, MINE, "9.00", TransactionStatus.SUCCESS, LocalDateTime.of(2026, 12, 2, 0, 0));
        payment("internal", MINE, ALSO_MINE, "50.00", TransactionStatus.SUCCESS, LocalDateTime.of(2026, 12, 3, 9, 0));
        payment("refused", MINE, OTHER, "100.00", TransactionStatus.FAILED, LocalDateTime.of(2026, 12, 4, 9, 0));
        payment("not-my-business-1", OTHER, MINE, "7.00", TransactionStatus.FAILED, LocalDateTime.of(2026, 12, 5, 9, 0));
        payment("not-my-business-2", OTHER, 4L, "8.00", TransactionStatus.SUCCESS, LocalDateTime.of(2026, 12, 6, 9, 0));
    }

    @Test
    void showsOnlyMyPaymentsWithTheNewestFirst() {
        assertCodes("refused", "internal", "received", "sent");
    }

    @Test
    void saysWhichWayTheMoneyMoved() {
        assertThat(search().getItems()).extracting(TransactionResponse::getDirection)
                .containsExactly(null, TransactionDirection.INTERNAL, TransactionDirection.CREDIT, TransactionDirection.DEBIT);
    }

    @ParameterizedTest
    @EnumSource(TransactionDirection.class)
    void theDirectionFilterAgreesWithTheDirectionShown(TransactionDirection direction) {
        filters.setDirection(direction);

        assertThat(search().getItems()).hasSize(1)
                .allSatisfy(item -> assertThat(item.getDirection()).isEqualTo(direction));
    }

    @Test
    void searchesByIdOrPartOfTheCodeInAnyCase() {
        filters.setSearch(" CEIV ");
        assertCodes("received");

        String id = transactionsRepository.findByTransCode("internal").orElseThrow().getTrasId().toString();
        filters.setSearch(id);
        assertCodes("internal");
    }

    @Test
    void searchTreatsWildcardsAsNormalCharacters() {
        filters.setSearch("%");
        assertCodes();
        filters.setSearch("_");
        assertCodes();
        filters.setSearch("\\");
        assertCodes();
    }

    @Test
    void combinesStatusDatesAndAmounts() {
        filters.setStatus(TransactionStatus.SUCCESS);
        filters.setFromDate(LocalDate.of(2026, 12, 1));
        filters.setToDate(LocalDate.of(2026, 12, 2));
        assertCodes("received", "sent");

        filters.setMinAmount(new BigDecimal("9.00"));
        filters.setMaxAmount(new BigDecimal("99.99"));
        assertCodes("received");
    }

    @Test
    void sortsAndPagesWithoutLosingRowsOfEqualValue() {
        filters.setSortBy("amount");
        filters.setSortDirection(Sort.Direction.ASC);
        filters.setSize(3);
        assertCodes("received", "internal", "refused");

        filters.setPage(2);
        assertCodes("sent");
        assertThat(search().getTotal()).isEqualTo(4);
        assertThat(search().getPageCount()).isEqualTo(2);
    }

    @Test
    void countsTheSamePaymentsTheHistoryShows() {
        Map<TransactionStatus, Long> counts = transactionsService.getMyStatusCounts(CUSTOMER).getBody().getResult();

        assertThat(counts).containsEntry(TransactionStatus.SUCCESS, 3L).containsEntry(TransactionStatus.FAILED, 1L)
                .containsEntry(TransactionStatus.SUSPENDED, 0L).containsEntry(TransactionStatus.INITIALED, 0L);
    }

    private void assertCodes(String... codes) {
        assertThat(search().getItems()).extracting(TransactionResponse::getTransCode).containsExactly(codes);
    }

    private PageResponse<TransactionResponse> search() {
        return transactionsService.getMyTransactions(filters, CUSTOMER).getBody().getResult();
    }

    private void payment(String code, Long from, Long to, String amount, TransactionStatus status, LocalDateTime createdAt) {
        transactionsRepository.save(new Transactions(null, code, from, to, new BigDecimal(amount), status,
                TransactionType.TRANSFER, createdAt));
    }
}
