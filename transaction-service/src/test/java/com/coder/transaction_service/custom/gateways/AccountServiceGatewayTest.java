package com.coder.transaction_service.custom.gateways;

import com.coder.transaction_service.custom.exceptions.RemoteInfrastructureException;
import com.coder.transaction_service.dto.reDto.AmountTransferReqDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class AccountServiceGatewayTest {

    private static final String MOVED = "{\"statusCode\":200,\"msg\":\"ok\",\"result\":true}";

    private AccountServiceGateway gateway;
    private MockRestServiceServer accountService;

    @BeforeEach
    void setUp() {
        RestTemplate restTemplate = new RestTemplate();
        accountService = MockRestServiceServer.createServer(restTemplate);
        gateway = new AccountServiceGateway(restTemplate);
        ReflectionTestUtils.setField(gateway, "ACCOUNT_SERVICE_URL", "http://account-service/account/");
    }

    @Test
    void tellsAccountServiceWhichCustomerIsPaying() {
        accountService.expect(requestTo("http://account-service/account/transfer-amount"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Auth-Customer-Id", "7"))
                .andExpect(jsonPath("$.transCode").value("T-1"))
                .andExpect(jsonPath("$.fromAccount").value(1))
                .andExpect(jsonPath("$.toAccount").value(2))
                .andRespond(withSuccess(MOVED, MediaType.APPLICATION_JSON));

        assertThat(gateway.executeRemoteTransfer(transfer(), 7L).getBody().getResult()).isTrue();
        accountService.verify();
    }

    @Test
    void sendsNoCustomerWhenNobodyIsLoggedIn() {
        accountService.expect(requestTo("http://account-service/account/transfer-amount"))
                .andExpect(headerDoesNotExist("X-Auth-Customer-Id"))
                .andRespond(withSuccess(MOVED, MediaType.APPLICATION_JSON));

        gateway.executeRemoteTransfer(transfer(), null);

        accountService.verify();
    }

    @Test
    void aRefusalIsPassedOnInsteadOfBeingTreatedAsAnOutage() {
        HttpClientErrorException refusal = new HttpClientErrorException(HttpStatus.BAD_REQUEST);

        assertThatThrownBy(() -> gateway.transferAmountFallbackMtd(transfer(), 7L, refusal)).isSameAs(refusal);
    }

    @Test
    void anOutageKeepsTheTransactionCodeForTheRecoveryJob() {
        assertThatThrownBy(() -> gateway.transferAmountFallbackMtd(transfer(), 7L, new ResourceAccessException("timed out")))
                .isInstanceOfSatisfying(RemoteInfrastructureException.class,
                        e -> assertThat(e.getTransCode()).isEqualTo("T-1"));
    }

    // with the details, so account-service can close the codes that never moved money
    @Test
    void asksAccountServiceToSettleTheWholeTransfer() {
        accountService.expect(requestTo("http://account-service/account/settle-transfers"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(headerDoesNotExist("X-Auth-User-Id"))
                .andExpect(jsonPath("$[0].transCode").value("T-1"))
                .andExpect(jsonPath("$[0].fromAccount").value(1))
                .andExpect(jsonPath("$[0].toAccount").value(2))
                .andExpect(jsonPath("$[0].amount").value(10.00))
                .andRespond(withSuccess("{\"statusCode\":200,\"msg\":\"x\",\"result\":[\"T-1\"]}", MediaType.APPLICATION_JSON));

        assertThat(gateway.settleTransfers(List.of(transfer())).getBody().getResult()).containsExactly("T-1");
    }

    @Test
    void readsTheAccountNumbersOfTheLoggedInCustomer() {
        accountService.expect(requestTo("http://account-service/account/my-accounts"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Auth-Customer-Id", "7"))
                .andRespond(withSuccess("{\"statusCode\":200,\"msg\":\"x\",\"result\":[{\"accountId\":1,\"balance\":5.00},{\"accountId\":2}]}",
                        MediaType.APPLICATION_JSON));

        assertThat(gateway.getCustomerAccountIds(7L)).containsExactlyInAnyOrder(1L, 2L);
    }

    @Test
    void neverTreatsAMissingAccountListAsNoAccounts() {
        accountService.expect(requestTo("http://account-service/account/my-accounts"))
                .andRespond(withSuccess("{\"statusCode\":200}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> gateway.getCustomerAccountIds(7L)).isInstanceOf(IllegalStateException.class);
    }

    private static AmountTransferReqDto transfer() {
        return AmountTransferReqDto.builder()
                .fromAccount(1L).toAccount(2L).amount(new BigDecimal("10.00")).transCode("T-1").build();
    }
}
