package com.coder.customer_service.service;

import com.coder.customer_service.dto.reqDto.CustomerRegistrationRequest;
import com.coder.customer_service.dto.reqDto.LoginDto;
import com.coder.customer_service.dto.resDto.CustomerRegistrationResponse;
import com.coder.customer_service.dto.resDto.CustomerResponse;

public interface CustomerDetailsService {
     CustomerRegistrationResponse registerCustomer(CustomerRegistrationRequest reqDto);

     String loginCustomer(LoginDto reqDto);

     CustomerResponse getCustomerById(Long customerId);
}
