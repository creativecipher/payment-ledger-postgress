package com.coder.customer_service.dto.resDto;

import lombok.*;
import lombok.experimental.Accessors;

@NoArgsConstructor
@AllArgsConstructor
@Getter
@Setter
@Accessors(chain = true)
public class CustomerRegistrationResponse {
    private Long customerId;
    private String firstName;
    private String lastName;
    private Long phoneNo;
    private String emailId;
//    private String password;

    // after registring customer provide token for afterward calling api
    private String token;

}


