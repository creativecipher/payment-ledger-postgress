package com.coder.api_gateway.apiSecurityPkg.filter;

import com.coder.api_gateway.apiSecurityPkg.util.JwtUtil;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Encoders;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.test.util.ReflectionTestUtils;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;

// "Own account only" depends on this filter: the customer id must come from the token, never from the client
class AuthenticationFilterTest {

    private static final String CUSTOMER_ID = "X-Auth-Customer-Id";
    private static final String USER_ID = "X-Auth-User-Id";
    private static final String TRANSFER = "/trans/create-transaction";

    // made up for each run, the real signing key is never needed here
    private final SecretKey signingKey = Jwts.SIG.HS256.key().build();

    private AuthenticationFilter filter;

    // headers that reached the service behind the gateway, null when the request was stopped
    private HttpHeaders forwarded;

    @BeforeEach
    void setUp() {
        JwtUtil jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret", Encoders.BASE64.encode(signingKey.getEncoded()));
        filter = new AuthenticationFilter(new RouteValidator(), jwtUtil);
    }

    @Test
    void takesTheCustomerFromTheTokenAndIgnoresTheOneSentByTheClient() {
        send(MockServerHttpRequest.post(TRANSFER)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(signingKey, 7L, Duration.ofMinutes(5)))
                .header(CUSTOMER_ID, "999")
                .header(USER_ID, "someone@else.com"));

        assertThat(forwarded.get(CUSTOMER_ID)).containsExactly("7");
        assertThat(forwarded.get(USER_ID)).containsExactly("anita@example.com");
    }

    @Test
    void aTokenWithoutACustomerDoesNotLetTheClientChooseOne() {
        send(MockServerHttpRequest.post(TRANSFER)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(signingKey, null, Duration.ofMinutes(5)))
                .header(CUSTOMER_ID, "999"));

        assertThat(forwarded.get(CUSTOMER_ID)).isNull();
    }

    @Test
    void stopsARequestWithoutAToken() {
        HttpStatusCode status = send(MockServerHttpRequest.post(TRANSFER).header(CUSTOMER_ID, "7"));

        assertThat(status).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(forwarded).isNull();
    }

    @Test
    void stopsAnExpiredToken() {
        assertStopped(token(signingKey, 7L, Duration.ofMinutes(-1)));
    }

    @Test
    void stopsATokenSignedWithAnotherKey() {
        assertStopped(token(Jwts.SIG.HS256.key().build(), 7L, Duration.ofMinutes(5)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/customer-auth/login", "/customer/register-customer"})
    void publicPagesNeedNoTokenButLoseAnyIdentityHeaders(String path) {
        send(MockServerHttpRequest.post(path).header(CUSTOMER_ID, "7").header(USER_ID, "anita@example.com"));

        assertThat(forwarded).isNotNull();
        assertThat(forwarded.get(CUSTOMER_ID)).isNull();
        assertThat(forwarded.get(USER_ID)).isNull();
    }

    @Test
    void anAddressThatOnlyContainsAPublicPathStillNeedsAToken() {
        HttpStatusCode status = send(MockServerHttpRequest.get("/account/customer-auth/login"));

        assertThat(status).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(forwarded).isNull();
    }

    private void assertStopped(String token) {
        HttpStatusCode status = send(MockServerHttpRequest.post(TRANSFER).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));

        assertThat(status).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(forwarded).isNull();
    }

    private HttpStatusCode send(MockServerHttpRequest.BaseBuilder<?> request) {
        MockServerWebExchange exchange = MockServerWebExchange.from(request);
        filter.apply(new AuthenticationFilter.Config()).filter(exchange, next -> {
            forwarded = next.getRequest().getHeaders();
            return Mono.empty();
        }).block();
        return exchange.getResponse().getStatusCode();
    }

    private static String token(SecretKey key, Long customerId, Duration validFor) {
        return Jwts.builder()
                .subject("anita@example.com")
                .claim("customerId", customerId)
                .expiration(Date.from(Instant.now().plus(validFor)))
                .signWith(key)
                .compact();
    }
}
