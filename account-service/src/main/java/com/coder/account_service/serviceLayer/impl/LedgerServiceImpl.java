package com.coder.account_service.serviceLayer.impl;

import com.coder.account_service.custom.ResponseVO;
import com.coder.account_service.custom.exceptions.ForbiddenException;
import com.coder.account_service.dto.reqDto.LedgerSearchRequest;
import com.coder.account_service.dto.resDto.AccountSummaryResponse;
import com.coder.account_service.dto.resDto.MonthlyTotalResponse;
import com.coder.account_service.dto.resDto.PageResponse;
import com.coder.account_service.entityLayer.enums.EntryType;
import com.coder.account_service.entityLayer.model.LedgerAudit;
import com.coder.account_service.repository.AccountRepository;
import com.coder.account_service.repository.LedgerAuditRepository;
import com.coder.account_service.repository.LedgerAuditRepository.MonthlyTotal;
import com.coder.account_service.serviceLayer.LedgerService;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class LedgerServiceImpl implements LedgerService {

    private static final int MONTHS_IN_SUMMARY = 6;

    private final AccountRepository accountRepository;

    private final LedgerAuditRepository ledgerAuditRepository;

    @Override
    public ResponseEntity<ResponseVO<PageResponse<LedgerAudit>>> getLedger(Long accountId, LedgerSearchRequest req, Long customerId) {
        checkOwner(accountId,customerId);

        // the id grows with every entry, so the newest entry is always first
        PageRequest pageRequest = PageRequest.of(req.getPage()-1, req.getSize(), Sort.by(Sort.Direction.DESC,"auditLog"));
        Page<LedgerAudit> entries = ledgerAuditRepository.findAll(matching(accountId,req),pageRequest);

        return ok("Ledger entries found: "+entries.getTotalElements(), PageResponse.of(entries));
    }

    @Override
    public ResponseEntity<ResponseVO<AccountSummaryResponse>> getSummary(Long accountId, Long customerId) {
        checkOwner(accountId,customerId);

        List<MonthlyTotal> totals = ledgerAuditRepository.findMonthlyTotals(accountId);

        List<MonthlyTotalResponse> monthly = new ArrayList<>();
        YearMonth thisMonth = YearMonth.now();
        for(int monthsAgo=MONTHS_IN_SUMMARY-1; monthsAgo>=0; monthsAgo--){
            YearMonth month = thisMonth.minusMonths(monthsAgo);
            List<MonthlyTotal> monthTotals = totals.stream()
                    .filter(total -> month.equals(YearMonth.of(total.getEntryYear(),total.getEntryMonth())))
                    .toList();
            monthly.add(new MonthlyTotalResponse(month.toString(), sum(monthTotals,EntryType.CREDIT), sum(monthTotals,EntryType.DEBIT)));
        }

        long totalTransactions = totals.stream().mapToLong(MonthlyTotal::getEntries).sum();
        return ok("Account summary found!", new AccountSummaryResponse(
                sum(totals,EntryType.CREDIT), sum(totals,EntryType.DEBIT), totalTransactions, monthly));
    }

    // the answer is the same for an unknown account, so nobody can find out which account numbers exist
    private void checkOwner(Long accountId, Long customerId){
        if(customerId==null || !accountRepository.existsByAccountIdAndCustomerId(accountId,customerId)){
            throw new ForbiddenException("You can only see your own accounts.");
        }
    }

    private Specification<LedgerAudit> matching(Long accountId, LedgerSearchRequest req){
        return (entry, query, cb) -> {
            List<Predicate> conditions = new ArrayList<>();
            conditions.add(cb.equal(entry.get("accountId"),accountId));
            if(req.getEntryType()!=null){
                conditions.add(cb.equal(entry.get("entryType"),req.getEntryType()));
            }
            if(req.getFromDate()!=null){
                conditions.add(cb.greaterThanOrEqualTo(entry.get("ledgerAuditCreatedAt"),req.getFromDate().atStartOfDay()));
            }
            if(req.getToDate()!=null){
                conditions.add(cb.lessThan(entry.get("ledgerAuditCreatedAt"),req.getToDate().plusDays(1).atStartOfDay()));
            }
            return cb.and(conditions.toArray(new Predicate[0]));
        };
    }

    private BigDecimal sum(List<MonthlyTotal> totals, EntryType entryType){
        return totals.stream()
                .filter(total -> total.getEntryType()==entryType)
                .map(MonthlyTotal::getTotal)
                .reduce(BigDecimal.ZERO,BigDecimal::add);
    }

    private <T> ResponseEntity<ResponseVO<T>> ok(String msg, T result){
        ResponseVO<T> res = new ResponseVO<>();
        res.setStatusCode(HttpStatus.OK.value());
        res.setMsg(msg);
        res.setResult(result);
        return new ResponseEntity<>(res,HttpStatus.OK);
    }
}
