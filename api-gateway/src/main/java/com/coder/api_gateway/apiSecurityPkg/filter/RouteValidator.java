package com.coder.api_gateway.apiSecurityPkg.filter;

import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.function.Predicate;

@Component
public class RouteValidator {

    // List of open, public endpoints that bypass JWT validation
    public static final List<String> openApiEndpints = List.of(
            "/customer/register-customer",
            "/customer-auth/login",
            "/eureka"
    );
    // the raw path must match exactly, otherwise an address that only contains a public path would skip the login check
    public Predicate<ServerHttpRequest> isSecured =
            request -> openApiEndpints
                    .stream()
                    .noneMatch(uri -> request.getURI().getRawPath().equals(uri));
}
