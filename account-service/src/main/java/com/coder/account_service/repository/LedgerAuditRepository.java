package com.coder.account_service.repository;

import com.coder.account_service.entityLayer.enums.EntryType;
import com.coder.account_service.entityLayer.model.LedgerAudit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;

@Repository
public interface LedgerAuditRepository extends JpaRepository<LedgerAudit,Long>, JpaSpecificationExecutor<LedgerAudit> {

    // one row for each month and entry type that has entries
    @Query("SELECT year(l.ledgerAuditCreatedAt) AS entryYear, month(l.ledgerAuditCreatedAt) AS entryMonth, " +
            " l.entryType AS entryType, SUM(l.amount) AS total, COUNT(l) AS entries " +
            " FROM LedgerAudit l " +
            " WHERE l.accountId = :accountId " +
            " GROUP BY year(l.ledgerAuditCreatedAt), month(l.ledgerAuditCreatedAt), l.entryType")
    List<MonthlyTotal> findMonthlyTotals(@Param("accountId") Long accountId);

    interface MonthlyTotal {
        int getEntryYear();
        int getEntryMonth();
        EntryType getEntryType();
        BigDecimal getTotal();
        long getEntries();
    }
}
