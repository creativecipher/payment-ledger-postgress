package com.coder.transaction_service.modelLayer.enums;

// how a successful payment looks to the logged-in customer
public enum TransactionDirection {
    DEBIT,    // sent to someone else
    CREDIT,   // received from someone else
    INTERNAL  // moved between two accounts of the same customer
}
