/** POST /customer-auth/login. The result is the token itself. */
export interface LoginRequest {
  emailId: string;
  password: string;
}

/** POST /customer/register-customer */
export interface RegistrationRequest {
  firstName: string;
  lastName: string;
  phoneNo: number;
  emailId: string;
  password: string;
}

/** GET /customer/{customerId} */
export interface Customer {
  customerId: number;
  firstName: string;
  lastName: string;
  phoneNo: number;
  emailId: string;
}

/** Registration also signs the customer in, so it returns a token with the details. */
export interface RegistrationResult extends Customer {
  token: string;
}
