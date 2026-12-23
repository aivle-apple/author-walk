package com.aivle.bookapp.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;

/**
 * AI 크레딧 사용 이력 (한 번 쓰면 바꾸지 않는 기록)
 *
 * 잔액이 바뀔 때마다 같은 트랜잭션에서 한 행씩 남깁니다.
 * 예) 가입 +100, 표지 -10, 표지 실패 환불 +10 (refundOf 가 -10 행을 가리킴)
 */
@Entity
@Table(name = "credit_ledger",
        uniqueConstraints = @UniqueConstraint(name = "uk_credit_ledger_refund_of", columnNames = "refund_of"),
        indexes = @Index(name = "idx_credit_ledger_user_id", columnList = "user_id"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CreditLedger {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 회원 탈퇴 시 이력도 함께 삭제 (DB 의 ON DELETE CASCADE)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", referencedColumnName = "user_id", nullable = false, updatable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    // 잔액 변화량 (지급, 환불은 양수 / 사용은 음수)
    @Column(nullable = false, updatable = false)
    private int delta;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 16)
    private Reason reason;

    // 환불 행이 가리키는 원래 사용 행 (UNIQUE 라 같은 사용을 두 번 환불할 수 없음)
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "refund_of", updatable = false)
    private CreditLedger refundOf;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    /**
     * 지급, 또는 사용의 이유 (환불은 REFUND)
     *
     * SIGNUP : 회원 가입 시 지급
     * SUMMARY : BOOK-07 작품 요약 및 분석
     * COVER : BOOK-08 AI 표지 생성 (장르·요약 기반)
     * COVER_CONTENT : 본문으로 바로 AI 표지 생성
     * REFUND : SUMMARY, COVER, COVER_CONTENT 실패 시 환불
     *
     */
    public enum Reason {
        SIGNUP("signup"), SUMMARY("summary"), COVER("cover"), COVER_CONTENT("cover_content"), REFUND("refund");

        @EnumeratedValue
        private final String value;

        Reason(String value) {
            this.value = value;
        }
    }

    private CreditLedger(User user, int delta, Reason reason, CreditLedger refundOf) {
        this.user = user;
        this.delta = delta;
        this.reason = reason;
        this.refundOf = refundOf;
    }

    // 지급 또는 사용 기록
    public static CreditLedger of(User user, int delta, Reason reason) {
        return new CreditLedger(user, delta, reason, null);
    }

    // 사용 기록에 대한 환불 기록
    public static CreditLedger refundOf(CreditLedger used) {
        return new CreditLedger(used.user, -used.delta, Reason.REFUND, used);
    }

    @PrePersist
    private void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
