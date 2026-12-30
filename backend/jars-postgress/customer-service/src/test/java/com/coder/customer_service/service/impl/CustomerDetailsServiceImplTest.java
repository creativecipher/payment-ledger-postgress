package com.coder.customer_service.service.impl;

import com.coder.customer_service.apiSecurityPkg.util.JwtGeneratorUtil;
import com.coder.customer_service.controller.CustomerAuthenicationController;
import com.coder.customer_service.controller.CustomerDetailsController;
import com.coder.customer_service.custom.exceptions.BadRequestException;
import com.coder.customer_service.custom.exceptions.GlobalExceptionHandler;
import com.coder.customer_service.custom.exceptions.InvalidInputException;
import com.coder.customer_service.custom.exceptions.UnauthorizedException;
import com.coder.customer_service.dto.reqDto.CustomerRegistrationRequest;
import com.coder.customer_service.dto.reqDto.LoginDto;
import com.coder.customer_service.dto.resDto.CustomerRegistrationResponse;
import com.coder.customer_service.model.CustomerDetails;
import com.coder.customer_service.repository.CustomerDetailsRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Encoders;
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
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class CustomerDetailsServiceImplTest {

    private static final String EMAIL = "anita@example.com";
    private static final String PASSWORD = "Correct#Password1";

    // made up for each run, the real signing key is never needed here
    private final SecretKey signingKey = Jwts.SIG.HS256.key().build();
    // lowest bcrypt strength, to keep the tests fast
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

    @Mock private CustomerDetailsRepository customerDetailsRepository;

    private CustomerDetailsServiceImpl customerService;

    @BeforeEach
    void setUp() {
        JwtGeneratorUtil jwtGeneratorUtil = new JwtGeneratorUtil();
        ReflectionTestUtils.setField(jwtGeneratorUtil, "secret", Encoders.BASE64.encode(signingKey.getEncoded()));
        customerService = new CustomerDetailsServiceImpl(customerDetailsRepository, passwordEncoder, jwtGeneratorUtil);
    }

    @Test
    void loginReturnsATokenThatNamesTheCustomer() {
        when(customerDetailsRepository.findByEmailId(EMAIL)).thenReturn(Optional.of(savedCustomer()));

        Claims token = read(customerService.loginCustomer(login(EMAIL, PASSWORD)));

        // account-service decides whose money can be spent from this customerId
        assertThat(token.get("customerId", Long.class)).isEqualTo(7L);
        assertThat(token.getSubject()).isEqualTo(EMAIL);
        assertThat(Duration.between(token.getIssuedAt().toInstant(), token.getExpiration().toInstant()))
                .isEqualTo(Duration.ofMinutes(30));
    }

    @Test
    void loginRefusesAWrongPassword() {
        when(customerDetailsRepository.findByEmailId(EMAIL)).thenReturn(Optional.of(savedCustomer()));

        assertThatThrownBy(() -> customerService.loginCustomer(login(EMAIL, "correct#password1")))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void loginRefusesAnUnknownEmail() {
        when(customerDetailsRepository.findByEmailId(EMAIL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> customerService.loginCustomer(login(EMAIL, PASSWORD)))
                .isInstanceOf(BadRequestException.class);
    }

    @ParameterizedTest
    @CsvSource(value = {"NULL,secret", "' ',secret", "anita@example.com,NULL", "anita@example.com,' '"}, nullValues = "NULL")
    void loginRefusesMissingFieldsWithoutLookingUpAnyone(String email, String password) {
        assertThatThrownBy(() -> customerService.loginCustomer(login(email, password)))
                .isInstanceOf(BadRequestException.class);
        verifyNoInteractions(customerDetailsRepository);
    }

    @Test
    void registrationStoresOnlyTheHashedPassword() {
        when(customerDetailsRepository.save(any())).thenAnswer(call -> {
            CustomerDetails customer = call.getArgument(0);
            customer.setCustomerId(7L);
            return customer;
        });

        CustomerRegistrationResponse response = customerService.registerCustomer(
                new CustomerRegistrationRequest("Anita", "Rao", 9800000000L, EMAIL, PASSWORD, null, null));

        ArgumentCaptor<CustomerDetails> saved = ArgumentCaptor.forClass(CustomerDetails.class);
        verify(customerDetailsRepository).save(saved.capture());
        assertThat(saved.getValue().getPassword()).isNotEqualTo(PASSWORD);
        assertThat(passwordEncoder.matches(PASSWORD, saved.getValue().getPassword())).isTrue();
        assertThat(read(response.getToken()).get("customerId", Long.class)).isEqualTo(7L);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void registrationRefusesABlankPassword(String password) {
        assertThatThrownBy(() -> customerService.registerCustomer(
                new CustomerRegistrationRequest("Anita", "Rao", 9800000000L, EMAIL, password, null, null)))
                .isInstanceOf(InvalidInputException.class)
                .hasMessage("Password is required and cannot be blank.");
        verifyNoInteractions(customerDetailsRepository);
    }

    // through the controllers and the error handler, so it checks what the customer really sees
    @ParameterizedTest
    @ValueSource(strings = {"/customer/register-customer", "/customer-auth/login"})
    void theCustomerIsToldThatThePasswordIsRequired(String url) throws Exception {
        MockMvc mvc = MockMvcBuilders
                .standaloneSetup(new CustomerDetailsController(customerService), new CustomerAuthenicationController(customerService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"emailId\":\"anita@example.com\",\"password\":\" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Password is required and cannot be blank."));
        verifyNoInteractions(customerDetailsRepository);
    }

    private Claims read(String token) {
        return Jwts.parser().verifyWith(signingKey).build().parseSignedClaims(token).getPayload();
    }

    private CustomerDetails savedCustomer() {
        return new CustomerDetails(7L, "Anita", "Rao", 9800000000L, EMAIL, passwordEncoder.encode(PASSWORD));
    }

    private static LoginDto login(String email, String password) {
        LoginDto dto = new LoginDto();
        dto.setEmailId(email);
        dto.setPassword(password);
        return dto;
    }
}
