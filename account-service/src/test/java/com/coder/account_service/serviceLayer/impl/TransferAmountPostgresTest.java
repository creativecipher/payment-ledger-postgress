package com.coder.account_service.serviceLayer.impl;

import com.coder.account_service.custom.ResponseVO;
import com.coder.account_service.custom.exceptions.BadRequestException;
import com.coder.account_service.custom.exceptions.ForbiddenException;
import com.coder.account_service.dto.reqDto.AmountTransferReqDto;
import com.coder.account_service.entityLayer.enums.AccountStatus;
import com.coder.account_service.entityLayer.enums.AccountType;
import com.coder.account_service.entityLayer.enums.EntryType;
import com.coder.account_service.entityLayer.model.BankDetails;
import com.coder.account_service.entityLayer.model.CustomerAccount;
import com.coder.account_service.entityLayer.model.LedgerAudit;
import com.coder.account_service.repository.AccountRepository;
import com.coder.account_service.repository.BankRepository;
import com.coder.account_service.repository.LedgerAuditRepository;
import com.coder.account_service.repository.ProcessedTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

// Runs the real transfer code against a throw-away Postgres that Docker starts for this class.
// It never touches your local database. Without Docker these tests are skipped, not failed.
@Testcontainers(disabledWithoutDocker = true)
@DataJpaTest(properties = {
        "ACCOUNT_SERVICE_DB_URI=replaced-by-the-container",
        "DB_USER=replaced-by-the-container",
        "DB_PASSWORD=replaced-by-the-container",
        "CUSTOMER_DETAILS_URL=http://not-used/",
        "MAX_LIMIT_TRANSFER=50000",
        "spring.jpa.show-sql=false"
})
@Import(AccountServiceImpl.class)
// each transfer must commit or roll back by itself, as it does in the running service
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class TransferAmountPostgresTest {

    private static final Long ANITA = 7L;
    private static final Long RAHUL = 8L;

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired private AccountServiceImpl accountService;
    @Autowired private AccountRepository accountRepository;
    @Autowired private BankRepository bankRepository;
    @Autowired private LedgerAuditRepository ledgerAuditRepository;
    @Autowired private ProcessedTransactionRepository processedTransactionRepository;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private JdbcTemplate jdbcTemplate;

    @MockitoBean private RestTemplate restTemplate;

    private Long anitaAccount;
    private Long rahulAccount;

    @BeforeEach
    void freshAccounts() {
        ledgerAuditRepository.deleteAll();
        processedTransactionRepository.deleteAll();
        accountRepository.deleteAll();
        bankRepository.deleteAll();

        BankDetails bank = bankRepository.save(new BankDetails(null, "Test Bank", "Main", "400001"));
        anitaAccount = accountRepository.save(account(bank, ANITA, "1000.00")).getAccountId();
        rahulAccount = accountRepository.save(account(bank, RAHUL, "200.00")).getAccountId();
    }

    @Test
    void savesBothBalancesAndBothLedgerRows() {
        accountService.transferAmount(transfer(anitaAccount, rahulAccount, "250.50", "T-1"), ANITA);

        assertBalances("749.50", "450.50");
        assertThat(ledgerAuditRepository.findAll())
                .extracting(LedgerAudit::getTransCode, LedgerAudit::getEntryType, LedgerAudit::getAccountId,
                        LedgerAudit::getBalanceBefore, LedgerAudit::getBalanceAfter)
                .containsExactlyInAnyOrder(
                        tuple("T-1", EntryType.DEBIT, anitaAccount, new BigDecimal("1000.00"), new BigDecimal("749.50")),
                        tuple("T-1", EntryType.CREDIT, rahulAccount, new BigDecimal("200.00"), new BigDecimal("450.50")));
        assertThat(processedTransactionRepository.findByTransCodes(Set.of("T-1", "T-2"))).contains(Set.of("T-1"));
    }

    @Test
    void aRefusedTransferLeavesNothingBehind() {
        assertThatThrownBy(() -> accountService.transferAmount(transfer(anitaAccount, rahulAccount, "1000.01", "T-1"), ANITA))
                .isInstanceOf(BadRequestException.class);

        assertBalances("1000.00", "200.00");
        assertThat(ledgerAuditRepository.count()).isZero();
        // if this row stayed, the recovery job would mark the refused transfer as successful
        assertThat(processedTransactionRepository.count()).isZero();
    }

    @Test
    void spendingFromSomeoneElsesAccountLeavesNothingBehind() {
        assertThatThrownBy(() -> accountService.transferAmount(transfer(anitaAccount, rahulAccount, "10.00", "T-1"), RAHUL))
                .isInstanceOf(ForbiddenException.class);

        assertBalances("1000.00", "200.00");
        assertThat(processedTransactionRepository.count()).isZero();
    }

    @Test
    void theSameTransactionCodeNeverMovesMoneyTwice() {
        accountService.transferAmount(transfer(anitaAccount, rahulAccount, "100.00", "T-1"), ANITA);
        accountService.transferAmount(transfer(anitaAccount, rahulAccount, "100.00", "T-1"), ANITA);

        assertBalances("900.00", "300.00");
        assertThat(ledgerAuditRepository.count()).isEqualTo(2);
    }

    @Test
    void repeatingATransactionCodeAnswersAlreadyProcessed() {
        accountService.transferAmount(transfer(anitaAccount, rahulAccount, "100.00", "T-1"), ANITA);

        ResponseEntity<ResponseVO<Boolean>> second =
                accountService.transferAmount(transfer(anitaAccount, rahulAccount, "100.00", "T-1"), ANITA);

        assertThat(second.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(second.getBody().getResult()).isTrue();
    }

    @Test
    void aTransactionCodeCannotBeReusedForADifferentTransfer() {
        accountService.transferAmount(transfer(anitaAccount, rahulAccount, "100.00", "T-1"), ANITA);

        assertThatThrownBy(() -> accountService.transferAmount(transfer(anitaAccount, rahulAccount, "150.00", "T-1"), ANITA))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("different transfer");
        assertBalances("900.00", "300.00");
    }

    @Test
    @Timeout(60)
    void theSameTransactionCodeSentTogetherMovesMoneyOnce() throws Exception {
        List<Callable<Boolean>> transfers = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            transfers.add(() -> accountService
                    .transferAmount(transfer(anitaAccount, rahulAccount, "100.00", "T-1"), ANITA)
                    .getBody().getResult());
        }

        assertThat(runTogether(transfers)).hasSize(10).containsOnly(true);
        assertBalances("900.00", "300.00");
    }

    @Test
    void aClosedTransferCanNeverMoveMoneyLater() {
        assertThat(settle("T-1")).isEmpty();

        assertThatThrownBy(() -> accountService.transferAmount(transfer(anitaAccount, rahulAccount, "100.00", "T-1"), ANITA))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("cancelled");
        assertBalances("1000.00", "200.00");
        assertThat(ledgerAuditRepository.count()).isZero();
        assertThat(accountService.verifyProcessedTransactions(Set.of("T-1")).getBody().getResult()).isEmpty();
        assertThat(settle("T-1")).isEmpty();
    }

    @Test
    void settlingKeepsATransferThatAlreadyMoved() {
        accountService.transferAmount(transfer(anitaAccount, rahulAccount, "100.00", "T-1"), ANITA);

        assertThat(settle("T-1", "T-2")).containsExactly("T-1");
        assertBalances("900.00", "300.00");
    }

    // the transfer has started, but waits for an account that something else has locked
    @Test
    @Timeout(60)
    void aTransferThatIsStillRunningIsNeverReportedAsNotMoved() throws Exception {
        TransactionTemplate dbTransaction = new TransactionTemplate(transactionManager);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<ResponseEntity<ResponseVO<Boolean>>> running = dbTransaction.execute(lock -> {
                accountRepository.findByIdForUpdate(anitaAccount);
                Future<ResponseEntity<ResponseVO<Boolean>>> started = pool.submit(() ->
                        accountService.transferAmount(transfer(anitaAccount, rahulAccount, "100.00", "T-1"), ANITA));
                while (waitingForALock() == 0) {
                    Thread.onSpinWait();
                }
                assertThatThrownBy(() -> settleInItsOwnThread("T-1")).isInstanceOf(ExecutionException.class);
                return started;
            });

            assertThat(running.get().getBody().getResult()).isTrue();
        } finally {
            pool.shutdownNow();
        }
        assertThat(settle("T-1")).containsExactly("T-1");
        assertBalances("900.00", "300.00");
    }

    @Test
    @Timeout(60)
    void transferringAndSettlingAtTheSameMomentAlwaysAgree() throws Exception {
        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            String transCode = "T-" + i;
            tasks.add(() -> {
                try {
                    return accountService.transferAmount(transfer(anitaAccount, rahulAccount, "10.00", transCode), ANITA)
                            .getBody().getResult();
                } catch (BadRequestException cancelled) {
                    return false;
                }
            });
            tasks.add(() -> settle(transCode).contains(transCode));
        }

        List<Boolean> results = runTogether(tasks);

        int moved = 0;
        for (int i = 0; i < 20; i++) {
            assertThat(results.get(2 * i + 1)).as("T-" + i).isEqualTo(results.get(2 * i));
            moved += results.get(2 * i) ? 1 : 0;
        }
        assertThat(balance(rahulAccount)).isEqualByComparingTo(new BigDecimal(200 + 10 * moved));
    }

    private Set<String> settle(String... transCodes) {
        List<AmountTransferReqDto> transfers = Stream.of(transCodes)
                .map(transCode -> transfer(anitaAccount, rahulAccount, "100.00", transCode)).toList();
        return accountService.settleTransfers(transfers).getBody().getResult();
    }

    private void settleInItsOwnThread(String transCode) throws Exception {
        ExecutorService other = Executors.newSingleThreadExecutor();
        try {
            other.submit(() -> settle(transCode)).get();
        } finally {
            other.shutdownNow();
        }
    }

    private int waitingForALock() {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM pg_locks WHERE NOT granted", Integer.class);
    }

    @Test
    void anAmountWithThreeDecimalsDoesNotCreateMoney() {
        assertThatThrownBy(() -> accountService.transferAmount(transfer(anitaAccount, rahulAccount, "0.015", "T-1"), ANITA))
                .isInstanceOf(BadRequestException.class);

        assertThat(balance(anitaAccount).add(balance(rahulAccount))).isEqualByComparingTo("1200.00");
    }

    @Test
    @Timeout(60)
    void transfersAtTheSameMomentCannotOverspend() throws Exception {
        // 1000.00 is enough for only three of these ten
        List<Callable<Boolean>> transfers = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            String transCode = "T-" + i;
            transfers.add(() -> {
                try {
                    accountService.transferAmount(transfer(anitaAccount, rahulAccount, "300.00", transCode), ANITA);
                    return true;
                } catch (BadRequestException insufficientBalance) {
                    return false;
                }
            });
        }

        assertThat(runTogether(transfers)).filteredOn(moved -> moved).hasSize(3);
        assertBalances("100.00", "1100.00");
        assertThat(ledgerAuditRepository.count()).isEqualTo(6);
    }

    @Test
    @Timeout(60)
    void transfersInOppositeDirectionsDoNotDeadlock() throws Exception {
        List<Callable<Boolean>> transfers = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            String transCode = "T-" + i;
            boolean fromAnita = i % 2 == 0;
            transfers.add(() -> {
                accountService.transferAmount(fromAnita
                        ? transfer(anitaAccount, rahulAccount, "10.00", transCode)
                        : transfer(rahulAccount, anitaAccount, "10.00", transCode), fromAnita ? ANITA : RAHUL);
                return true;
            });
        }

        assertThat(runTogether(transfers)).hasSize(10).containsOnly(true);
        assertBalances("1000.00", "200.00");
    }

    private static List<Boolean> runTogether(List<Callable<Boolean>> tasks) throws InterruptedException, ExecutionException {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Boolean>> futures = new ArrayList<>();
            for (Callable<Boolean> task : tasks) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();
            List<Boolean> results = new ArrayList<>();
            for (Future<Boolean> future : futures) {
                results.add(future.get());
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private void assertBalances(String anita, String rahul) {
        assertThat(balance(anitaAccount)).isEqualByComparingTo(anita);
        assertThat(balance(rahulAccount)).isEqualByComparingTo(rahul);
    }

    private BigDecimal balance(Long accountId) {
        return accountRepository.findById(accountId).orElseThrow().getBalance();
    }

    private static CustomerAccount account(BankDetails bank, Long customerId, String balance) {
        CustomerAccount account = new CustomerAccount();
        account.setBankDetails(bank);
        account.setCustomerId(customerId);
        account.setAccountType(AccountType.SAVINGS);
        account.setAccountStatus(AccountStatus.ACTIVE);
        account.setBalance(new BigDecimal(balance));
        return account;
    }

    private static AmountTransferReqDto transfer(Long from, Long to, String amount, String transCode) {
        AmountTransferReqDto req = new AmountTransferReqDto();
        req.setFromAccount(from);
        req.setToAccount(to);
        req.setAmount(new BigDecimal(amount));
        req.setTransCode(transCode);
        return req;
    }
}
