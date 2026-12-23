package com.aivle.bookapp.repository;

import com.aivle.bookapp.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, String> {
    Optional<User> findByUserId(String userId);
    boolean existsByUserId(String userId);

    // 크레딧 차감 : 잔액이 충분할 때만 줄임. 바뀐 행 수 0 = 잔액 부족 (읽고 고치는 사이에 다른 요청이 끼어들 틈(TOC-TOU) 이 없음)
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update User u set u.credits = u.credits - :cost where u.userId = :userId and u.credits >= :cost")
    int deductCredits(@Param("userId") String userId, @Param("cost") int cost);

    // 크레딧 추가 (환불)
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update User u set u.credits = u.credits + :amount where u.userId = :userId")
    int addCredits(@Param("userId") String userId, @Param("amount") int amount);
}
