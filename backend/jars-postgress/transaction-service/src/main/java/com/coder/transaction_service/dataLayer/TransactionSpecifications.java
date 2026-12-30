package com.coder.transaction_service.dataLayer;

import com.coder.transaction_service.dto.reDto.TransactionSearchRequest;
import com.coder.transaction_service.modelLayer.enums.TransactionStatus;
import com.coder.transaction_service.modelLayer.model.Transactions;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class TransactionSpecifications {

    // Payments the customer sent, whatever their status, and payments they received.
    // A payment to the customer that did not go through is only the sender's business.
    public static Specification<Transactions> matching(TransactionSearchRequest req, Set<Long> customerAccounts){
        return (transaction, query, cb) -> {
            Predicate sent = transaction.get("fromAccount").in(customerAccounts);
            Predicate toCustomer = transaction.get("toAccount").in(customerAccounts);
            Predicate success = cb.equal(transaction.get("transStatus"),TransactionStatus.SUCCESS);

            List<Predicate> conditions = new ArrayList<>();
            conditions.add(cb.or(sent, cb.and(toCustomer,success)));

            if(req.getSearch()!=null && !req.getSearch().isBlank()){
                String search = req.getSearch().trim();
                // % and _ have a special meaning in LIKE, here they are normal characters
                String pattern = "%"+search.toLowerCase().replaceAll("([\\\\%_])","\\\\$1")+"%";
                Predicate byCode = cb.like(cb.lower(transaction.get("transCode")),pattern,'\\');
                // 18 digits always fit in a Long
                conditions.add(search.matches("\\d{1,18}")
                        ? cb.or(byCode, cb.equal(transaction.get("trasId"),Long.valueOf(search)))
                        : byCode);
            }
            if(req.getFromDate()!=null){
                conditions.add(cb.greaterThanOrEqualTo(transaction.get("transCreatedAt"),req.getFromDate().atStartOfDay()));
            }
            if(req.getToDate()!=null){
                conditions.add(cb.lessThan(transaction.get("transCreatedAt"),req.getToDate().plusDays(1).atStartOfDay()));
            }
            if(req.getStatus()!=null){
                conditions.add(cb.equal(transaction.get("transStatus"),req.getStatus()));
            }
            if(req.getMinAmount()!=null){
                conditions.add(cb.greaterThanOrEqualTo(transaction.get("amount"),req.getMinAmount()));
            }
            if(req.getMaxAmount()!=null){
                conditions.add(cb.lessThanOrEqualTo(transaction.get("amount"),req.getMaxAmount()));
            }
            // must give the same answer as TransactionResponse.directionOf
            if(req.getDirection()!=null){
                conditions.add(success);
                conditions.add(switch(req.getDirection()){
                    case DEBIT -> cb.not(toCustomer);
                    case CREDIT -> cb.not(sent);
                    case INTERNAL -> cb.and(sent,toCustomer);
                });
            }
            return cb.and(conditions.toArray(new Predicate[0]));
        };
    }
}
