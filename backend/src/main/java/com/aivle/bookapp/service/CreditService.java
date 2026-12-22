package com.aivle.bookapp.service;

import com.aivle.bookapp.domain.CreditLedger;
import com.aivle.bookapp.domain.User;
import com.aivle.bookapp.exception.UsageLimitExceededException;
import com.aivle.bookapp.repository.CreditLedgerRepository;
import com.aivle.bookapp.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * AI 크레딧 차감, 환불, 지급
 *
 * 잔액은 조건부 UPDATE 로만 바꾸고, 같은 트랜잭션에서 이력(credit_ledger)을 한 행씩 남깁니다.
 * 차감과 환불은 각자 트랜잭션으로 바로 커밋합니다.
 * (OpenAI 호출은 수십 초 걸릴 수 있어 트랜잭션 밖에서 하고, 실패하면 환불을 따로 커밋)
 */
@Service
@RequiredArgsConstructor
public class CreditService {

    // 기능별 사용 크레딧 (가입 지급량은 User.SIGNUP_CREDITS)
    public static final int SUMMARY_COST = 1;
    public static final int COVER_COST = 10;
    public static final int COVER_CONTENT_COST = 10; // 본문 바로 생성 (긴 본문은 OpenAI 비용이 더 들 수 있어 향후 조정)

    private final UserRepository userRepository;
    private final CreditLedgerRepository creditLedgerRepository;

    /**
     * 크레딧 사용 : 잔액이 충분하면 차감하고 사용 이력을 남깁니다
     * @return 사용 이력 ID (실패 시 refund 에 넘김)
     * @throws UsageLimitExceededException 잔액 부족 (429)
     */
    @Transactional
    public Long use(String userId, CreditLedger.Reason reason, int cost) {
        if (userRepository.deductCredits(userId, cost) == 0) {
            throw new UsageLimitExceededException(
                    "크레딧이 부족합니다. (필요 " + cost + ")");
        }

        User user = userRepository.getReferenceById(userId); // SELECT 없이 FK 용 참조만
        return creditLedgerRepository.save(CreditLedger.of(user, -cost, reason)).getId();
    }

    /**
     * 환불 : 사용 이력만큼 되돌리고 환불 이력을 남깁니다
     * 같은 사용 이력을 두 번 환불하면 refund_of UNIQUE 제약으로 실패합니다
     */
    @Transactional
    public void refund(Long usedLedgerId) {
        CreditLedger used = creditLedgerRepository.findById(usedLedgerId)
                .orElseThrow(() -> new IllegalStateException("환불할 사용 이력이 없습니다: " + usedLedgerId));

        CreditLedger refund = CreditLedger.refundOf(used);
        userRepository.addCredits(used.getUser().getUserId(), refund.getDelta()); // LAZY 프록시라 ID 만 꺼내고 SELECT 없음
        creditLedgerRepository.save(refund);
    }

    /**
     * 가입 지급 이력 : 잔액은 User 의 기본값(SIGNUP_CREDITS)으로 이미 들어 있으므로 이력만 남깁니다
     * 회원가입 트랜잭션 안에서 호출
     */
    @Transactional
    public void recordSignup(User user) {
        creditLedgerRepository.save(
                CreditLedger.of(user, User.SIGNUP_CREDITS, CreditLedger.Reason.SIGNUP));
    }
}
