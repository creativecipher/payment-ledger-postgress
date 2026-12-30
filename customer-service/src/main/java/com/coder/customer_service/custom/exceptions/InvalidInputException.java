package com.coder.customer_service.custom.exceptions;

// a mistake in what the customer typed, so its message is safe to show them
public class InvalidInputException extends BadRequestException{
    public InvalidInputException(String msg){
        super(msg);
    }
}
