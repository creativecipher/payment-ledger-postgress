package com.coder.account_service.repository;

import com.coder.account_service.entityLayer.model.ProcessedTransaction;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;

@Repository
public interface ProcessedTransactionRepository extends JpaRepository<ProcessedTransaction,Long> {

    @Query("  SELECT t.transCode FROM ProcessedTransaction t " +
            " WHERE t.transCode in ( :transCodes ) AND t.cancelled = false ")
    Optional<Set<String>> findByTransCodes(@Param("transCodes") Set<String> transCodes);

    Optional<ProcessedTransaction> findByTransCode(String transCode);

    // returns 1 when the code is new, 0 when it was already used
    @Modifying
    @Query(value = "INSERT INTO processed_transaction " +
            " (from_account_id, to_account_id, trans_code, trans_amount, processed_trans_created_at) " +
            " VALUES (:fromAccount, :toAccount, :transCode, :amount, :createdAt) " +
            " ON CONFLICT DO NOTHING ", nativeQuery = true)
    int insertIfNew(@Param("fromAccount") Long fromAccount, @Param("toAccount") Long toAccount,
                    @Param("transCode") String transCode, @Param("amount") BigDecimal amount,
                    @Param("createdAt") LocalDateTime createdAt);

    // Closes a code that was never used. If a transfer with this code is still running, the database makes this wait
    // for its result. After 3 seconds it gives up with an error, so waiting calls cannot use up all connections
    @Transactional
    @Modifying
    @QueryHints(@QueryHint(name = "jakarta.persistence.query.timeout", value = "3000"))
    @Query(value = "INSERT INTO processed_transaction " +
            " (from_account_id, to_account_id, trans_code, trans_amount, processed_trans_created_at, cancelled) " +
            " VALUES (:fromAccount, :toAccount, :transCode, :amount, :createdAt, true) " +
            " ON CONFLICT DO NOTHING ", nativeQuery = true)
    int cancelIfNew(@Param("fromAccount") Long fromAccount, @Param("toAccount") Long toAccount,
                    @Param("transCode") String transCode, @Param("amount") BigDecimal amount,
                    @Param("createdAt") LocalDateTime createdAt);

//    boolean existsByTransCode(String transCode);
}
