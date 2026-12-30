package com.coder.account_service.serviceLayer.impl;

import com.coder.account_service.controllerLayer.AccountController;
import com.coder.account_service.custom.ResponseVO;
import com.coder.account_service.custom.exceptions.BadRequestException;
import com.coder.account_service.custom.exceptions.ForbiddenException;
import com.coder.account_service.custom.exceptions.GlobalExceptionHandler;
import com.coder.account_service.custom.exceptions.ResourceNotFoundException;
import com.coder.account_service.dto.reqDto.AccountCreationRequest;
import com.coder.account_service.dto.reqDto.AmountTransferReqDto;
import com.coder.account_service.dto.resDto.AccountResponse;
import com.coder.account_service.entityLayer.CustomerServiceModel.CustomerDetails;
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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Money rules only: every repository is a mock, so these tests need no database
@ExtendWith(MockitoExtension.class)
class AccountServiceImplTest {

    private static final Long SENDER_CUSTOMER = 7L;
    private static final Long RECEIVER_CUSTOMER = 8L;
    private static final Long SENDER_ACCOUNT = 1L;
    private static final Long RECEIVER_ACCOUNT = 2L;

    @Mock private AccountRepository accountRepository;
    @Mock private BankRepository bankRepository;
    @Mock private RestTemplate restTemplate;
    @Mock private ProcessedTransactionRepository processedTransactionRepository;
    @Mock private LedgerAuditRepository ledgerAuditRepository;

    @Captor private ArgumentCaptor<List<LedgerAudit>> ledgerCaptor;

    private AccountServiceImpl accountService;

    @BeforeEach
    void setUp() {
        accountService = new AccountServiceImpl(accountRepository, bankRepository, restTemplate,
                processedTransactionRepository, ledgerAuditRepository);
        ReflectionTestUtils.setField(accountService, "MAX_LIMIT_TRANSFER", new BigDecimal("50000"));
        ReflectionTestUtils.setField(accountService, "OPENING_BALANCE", new BigDecimal("1000.00"));
        ReflectionTestUtils.setField(accountService, "CUSTOMER_DETAILS_URL", "http://customer-service/customer/");
    }

    @Nested
    @DisplayName("transferAmount")
    class TransferAmount {

        private CustomerAccount sender;
        private CustomerAccount receiver;

        @BeforeEach
        void accounts() {
            sender = account(SENDER_ACCOUNT, SENDER_CUSTOMER, "100000.00");
            receiver = account(RECEIVER_ACCOUNT, RECEIVER_CUSTOMER, "500.00");
            lenient().when(processedTransactionRepository.insertIfNew(any(), any(), any(), any(), any())).thenReturn(1);
            lenient().when(accountRepository.findByIdForUpdate(SENDER_ACCOUNT)).thenReturn(Optional.of(sender));
            lenient().when(accountRepository.findByIdForUpdate(RECEIVER_ACCOUNT)).thenReturn(Optional.of(receiver));
        }

        @Test
        void movesTheAmountFromSenderToReceiver() {
            ResponseEntity<ResponseVO<Boolean>> response = accountService.transferAmount(transfer("250.50"), SENDER_CUSTOMER);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getBody().getResult()).isTrue();
            assertBalances("99749.50", "750.50");
        }

        @Test
        void writesOneDebitAndOneCreditInTheLedger() {
            accountService.transferAmount(transfer("250.50"), SENDER_CUSTOMER);

            verify(ledgerAuditRepository).saveAll(ledgerCaptor.capture());
            assertThat(ledgerCaptor.getValue())
                    .extracting(LedgerAudit::getEntryType, LedgerAudit::getAccountId, LedgerAudit::getAmount,
                            LedgerAudit::getBalanceBefore, LedgerAudit::getBalanceAfter)
                    .containsExactlyInAnyOrder(
                            tuple(EntryType.DEBIT, SENDER_ACCOUNT, new BigDecimal("250.50"),
                                    new BigDecimal("100000.00"), new BigDecimal("99749.50")),
                            tuple(EntryType.CREDIT, RECEIVER_ACCOUNT, new BigDecimal("250.50"),
                                    new BigDecimal("500.00"), new BigDecimal("750.50")));
        }

        @Test
        void movesMoneyTheRightWayWhenTheSenderHasTheHigherAccountId() {
            AmountTransferReqDto req = transfer("100.00");
            req.setFromAccount(RECEIVER_ACCOUNT);
            req.setToAccount(SENDER_ACCOUNT);

            accountService.transferAmount(req, RECEIVER_CUSTOMER);

            assertBalances("100100.00", "400.00");
        }

        @Test
        void allowsSendingTheWholeBalance() {
            sender.setBalance(new BigDecimal("300.00"));

            accountService.transferAmount(transfer("300.00"), SENDER_CUSTOMER);

            assertBalances("0.00", "800.00");
        }

        @Test
        void refusesWhenTheBalanceIsTooLow() {
            sender.setBalance(new BigDecimal("300.00"));

            assertThatThrownBy(() -> accountService.transferAmount(transfer("300.01"), SENDER_CUSTOMER))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Insufficient balance");
            assertBalances("300.00", "500.00");
            assertNothingWritten();
        }

        @Test
        void allowsExactlyTheLimit() {
            accountService.transferAmount(transfer("50000.00"), SENDER_CUSTOMER);

            assertBalances("50000.00", "50500.00");
        }

        @Test
        void refusesAnAmountAboveTheLimit() {
            assertThatThrownBy(() -> accountService.transferAmount(transfer("50000.01"), SENDER_CUSTOMER))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("limit");
            assertNothingWritten();
        }

        @ParameterizedTest
        @ValueSource(strings = {"0", "0.00", "-1", "-0.01"})
        void refusesZeroAndNegativeAmounts(String amount) {
            assertThatThrownBy(() -> accountService.transferAmount(transfer(amount), SENDER_CUSTOMER))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Invalid transfer amount");
            assertNothingWritten();
        }

        @ParameterizedTest
        @EnumSource(value = AccountStatus.class, names = "ACTIVE", mode = EnumSource.Mode.EXCLUDE)
        void refusesWhenTheSenderAccountIsNotActive(AccountStatus status) {
            sender.setAccountStatus(status);

            assertThatThrownBy(() -> accountService.transferAmount(transfer("10.00"), SENDER_CUSTOMER))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Source account is not ACTIVE");
            assertNothingWritten();
        }

        @ParameterizedTest
        @EnumSource(value = AccountStatus.class, names = "ACTIVE", mode = EnumSource.Mode.EXCLUDE)
        void refusesWhenTheReceiverAccountIsNotActive(AccountStatus status) {
            receiver.setAccountStatus(status);

            assertThatThrownBy(() -> accountService.transferAmount(transfer("10.00"), SENDER_CUSTOMER))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Destination account is not ACTIVE");
            assertNothingWritten();
        }

        @Test
        void refusesSpendingFromSomeoneElsesAccount() {
            assertThatThrownBy(() -> accountService.transferAmount(transfer("10.00"), RECEIVER_CUSTOMER))
                    .isInstanceOf(ForbiddenException.class)
                    .hasMessageContaining("your own account");
            assertBalances("100000.00", "500.00");
            assertNothingWritten();
        }

        @Test
        void refusesWhenNobodyIsLoggedIn() {
            assertThatThrownBy(() -> accountService.transferAmount(transfer("10.00"), null))
                    .isInstanceOf(ForbiddenException.class);
            verifyNoInteractions(accountRepository, processedTransactionRepository, ledgerAuditRepository);
        }

        @Test
        void refusesWhenTheReceiverAccountDoesNotExist() {
            when(accountRepository.findByIdForUpdate(RECEIVER_ACCOUNT)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> accountService.transferAmount(transfer("10.00"), SENDER_CUSTOMER))
                    .isInstanceOf(ResourceNotFoundException.class);
            assertNothingWritten();
        }

        @ParameterizedTest
        @ValueSource(strings = {"0.001", "0.015", "10.999"})
        void refusesMoreThanTwoDecimals(String amount) {
            assertThatThrownBy(() -> accountService.transferAmount(transfer(amount), SENDER_CUSTOMER))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("2 decimal places");
            assertNothingWritten();
        }

        @Test
        void allowsExtraZerosAfterTheSecondDecimal() {
            accountService.transferAmount(transfer("10.5000"), SENDER_CUSTOMER);

            assertBalances("99989.50", "510.50");
        }

        @Test
        void refusesATransferWithoutATransactionCode() {
            AmountTransferReqDto req = transfer("10.00");
            req.setTransCode("  ");

            assertThatThrownBy(() -> accountService.transferAmount(req, SENDER_CUSTOMER))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Transaction code");
        }

        @Test
        void refusesATransferToTheSameAccount() {
            AmountTransferReqDto req = transfer("10.00");
            req.setToAccount(SENDER_ACCOUNT);

            assertThatThrownBy(() -> accountService.transferAmount(req, SENDER_CUSTOMER))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("same account");
        }

        @Test
        void refusesATransferToTheSameAccountWhenTheIdIsAbove127() {
            CustomerAccount account = account(1000L, SENDER_CUSTOMER, "100.00");
            lenient().when(accountRepository.findByIdForUpdate(1000L)).thenReturn(Optional.of(account));
            AmountTransferReqDto req = transfer("10.00");
            // parsed separately, the same way two JSON fields are
            req.setFromAccount(Long.valueOf("1000"));
            req.setToAccount(Long.valueOf("1000"));

            assertThatThrownBy(() -> accountService.transferAmount(req, SENDER_CUSTOMER))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("same account");
        }

        private void assertBalances(String senderBalance, String receiverBalance) {
            assertThat(sender.getBalance()).isEqualByComparingTo(senderBalance);
            assertThat(receiver.getBalance()).isEqualByComparingTo(receiverBalance);
        }

        private void assertNothingWritten() {
            verify(accountRepository, never()).save(any());
            verify(ledgerAuditRepository, never()).saveAll(any());
        }
    }

    @Nested
    @DisplayName("createAccount")
    class CreateAccount {

        private static final Long BANK = 1L;

        @Captor private ArgumentCaptor<CustomerAccount> accountCaptor;

        @Test
        void opensAnActiveAccountForTheLoggedInCustomer() {
            customerServiceKnowsTheCustomer();
            when(bankRepository.findById(BANK)).thenReturn(Optional.of(new BankDetails()));
            when(accountRepository.save(any())).thenAnswer(call -> call.getArgument(0));

            ResponseEntity<?> response = accountService.createAccount(newAccount(), SENDER_CUSTOMER);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
            verify(accountRepository).save(accountCaptor.capture());
            CustomerAccount saved = accountCaptor.getValue();
            assertThat(saved.getCustomerId()).isEqualTo(SENDER_CUSTOMER);
            assertThat(saved.getAccountStatus()).isEqualTo(AccountStatus.ACTIVE);
            assertThat(saved.getAccountType()).isEqualTo(AccountType.SAVINGS);
            assertThat(saved.getBalance()).isEqualByComparingTo("1000.00");
        }

        @Test
        void refusesOpeningAnAccountForSomeoneElse() {
            assertThatThrownBy(() -> accountService.createAccount(newAccount(), RECEIVER_CUSTOMER))
                    .isInstanceOf(ForbiddenException.class);
            verifyNoInteractions(restTemplate, accountRepository);
        }

        @Test
        void refusesWhenNobodyIsLoggedIn() {
            assertThatThrownBy(() -> accountService.createAccount(newAccount(), null))
                    .isInstanceOf(ForbiddenException.class);
            verifyNoInteractions(restTemplate, accountRepository);
        }

        @Test
        void refusesAnUnknownBank() {
            customerServiceKnowsTheCustomer();
            when(bankRepository.findById(BANK)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> accountService.createAccount(newAccount(), SENDER_CUSTOMER))
                    .isInstanceOf(ResourceNotFoundException.class);
            verify(accountRepository, never()).save(any());
        }

        @Test
        void opensNothingWhenCustomerServiceIsDown() {
            when(restTemplate.exchange(any(String.class), eq(HttpMethod.GET), isNull(), any(ParameterizedTypeReference.class)))
                    .thenThrow(new ResourceAccessException("connection refused"));

            assertThatThrownBy(() -> accountService.createAccount(newAccount(), SENDER_CUSTOMER))
                    .isInstanceOf(RuntimeException.class);
            verifyNoInteractions(accountRepository);
        }

        private void customerServiceKnowsTheCustomer() {
            CustomerDetails customer = new CustomerDetails();
            customer.setCustomerId(SENDER_CUSTOMER);
            ResponseVO<CustomerDetails> body = new ResponseVO<>();
            body.setStatusCode(HttpStatus.OK.value());
            body.setResult(customer);
            when(restTemplate.exchange(eq("http://customer-service/customer/" + SENDER_CUSTOMER), eq(HttpMethod.GET),
                    isNull(), any(ParameterizedTypeReference.class))).thenReturn(ResponseEntity.ok(body));
        }

        private AccountCreationRequest newAccount() {
            return new AccountCreationRequest(SENDER_CUSTOMER, BANK, AccountType.SAVINGS);
        }
    }

    // through the controller and the error handler, so it checks what the customer really sees
    @Nested
    @DisplayName("my-accounts and opening balance over HTTP")
    class OverHttp {

        private MockMvc mvc;

        @BeforeEach
        void controller() {
            mvc = MockMvcBuilders.standaloneSetup(new AccountController(accountService))
                    .setControllerAdvice(new GlobalExceptionHandler())
                    .build();
        }

        @Test
        void listsOnlyTheAccountsOfTheLoggedInCustomer() throws Exception {
            CustomerAccount account = account(SENDER_ACCOUNT, SENDER_CUSTOMER, "749.50");
            account.setAccountType(AccountType.SAVINGS);
            account.setBankDetails(new BankDetails(1L, "My Bank", "Main Branch", "400001"));
            when(accountRepository.findByCustomerIdOrderByAccountId(SENDER_CUSTOMER)).thenReturn(List.of(account));

            mvc.perform(get("/account/my-accounts").header("X-Auth-Customer-Id", SENDER_CUSTOMER))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.result.length()").value(1))
                    .andExpect(jsonPath("$.result[0].accountId").value(SENDER_ACCOUNT))
                    .andExpect(jsonPath("$.result[0].accountType").value("SAVINGS"))
                    .andExpect(jsonPath("$.result[0].accountStatus").value("ACTIVE"))
                    .andExpect(jsonPath("$.result[0].balance").value(749.50))
                    .andExpect(jsonPath("$.result[0].bankName").value("My Bank"));
        }

        @Test
        void listsNothingWhenNobodyIsLoggedIn() throws Exception {
            mvc.perform(get("/account/my-accounts")).andExpect(status().isForbidden());
            verifyNoInteractions(accountRepository);
        }

        @Test
        void customersCannotCloseTransfers() throws Exception {
            mvc.perform(post("/account/settle-transfers").header("X-Auth-User-Id", "anita@example.test")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("[{\"transCode\":\"T-1\",\"fromAccount\":1,\"toAccount\":2,\"amount\":10}]"))
                    .andExpect(status().isForbidden());
            verifyNoInteractions(processedTransactionRepository);
        }

        @Test
        void ignoresABalanceSentByTheCustomer() throws Exception {
            ResponseVO<CustomerDetails> body = new ResponseVO<>();
            body.setStatusCode(HttpStatus.OK.value());
            body.setResult(new CustomerDetails());
            when(restTemplate.exchange(any(String.class), eq(HttpMethod.GET), isNull(), any(ParameterizedTypeReference.class)))
                    .thenReturn(ResponseEntity.ok(body));
            when(bankRepository.findById(1L)).thenReturn(Optional.of(new BankDetails()));
            when(accountRepository.save(any())).thenAnswer(call -> call.getArgument(0));

            mvc.perform(post("/account/create-account").header("X-Auth-Customer-Id", SENDER_CUSTOMER)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"customerId\":7,\"bankId\":1,\"accountType\":\"SAVINGS\",\"balance\":9999999}"))
                    .andExpect(status().isCreated());

            ArgumentCaptor<CustomerAccount> saved = ArgumentCaptor.forClass(CustomerAccount.class);
            verify(accountRepository).save(saved.capture());
            assertThat(saved.getValue().getBalance()).isEqualByComparingTo("1000.00");
        }
    }

    private static CustomerAccount account(Long accountId, Long customerId, String balance) {
        CustomerAccount account = new CustomerAccount();
        account.setAccountId(accountId);
        account.setCustomerId(customerId);
        account.setAccountStatus(AccountStatus.ACTIVE);
        account.setBalance(new BigDecimal(balance));
        return account;
    }

    private static AmountTransferReqDto transfer(String amount) {
        AmountTransferReqDto req = new AmountTransferReqDto();
        req.setFromAccount(SENDER_ACCOUNT);
        req.setToAccount(RECEIVER_ACCOUNT);
        req.setAmount(new BigDecimal(amount));
        req.setTransCode("T-1");
        return req;
    }
}
