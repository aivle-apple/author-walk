package com.aivle.bookapp.repository;

import com.aivle.bookapp.domain.CreditLedger;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CreditLedgerRepository extends JpaRepository<CreditLedger, Long> {

    // 회원의 이력 합계 (잔액과 같아야 함, 테스트와 점검용)
    @Query("select coalesce(sum(c.delta), 0) from CreditLedger c where c.user.userId = :userId")
    long sumDeltaByUserId(@Param("userId") String userId);
}
