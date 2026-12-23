package com.aivle.bookapp.credit;

import com.aivle.bookapp.domain.CreditLedger;
import com.aivle.bookapp.domain.User;
import com.aivle.bookapp.exception.UsageLimitExceededException;
import com.aivle.bookapp.repository.CreditLedgerRepository;
import com.aivle.bookapp.repository.UserRepository;
import com.aivle.bookapp.service.CreditService;
import com.aivle.bookapp.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * AI 크레딧 차감, 환불, 가입 지급 테스트
 *
 * CreditService 는 차감과 환불을 각자 트랜잭션으로 바로 커밋하므로
 * 테스트 클래스에 @Transactional 을 붙이지 않고, 테스트마다 회원을 만들고 탈퇴로 정리합니다.
 * (탈퇴하면 credit_ledger 도 ON DELETE CASCADE 로 함께 삭제)
 */
@SpringBootTest
class CreditServiceTest {

    @Autowired
    CreditService creditService;

    @Autowired
    UserService userService;

    @Autowired
    UserRepository userRepository;

    @Autowired
    CreditLedgerRepository creditLedgerRepository;

    @Autowired
    PlatformTransactionManager transactionManager;

    String userId;

    @BeforeEach
    void signup() {
        userId = "c" + UUID.randomUUID().toString().replace("-", "").substring(0, 10); // 가입 규칙 2~15자
        userService.signup(userId, "password1234!");
    }

    @AfterEach
    void withdraw() {
        userRepository.findById(userId).ifPresent(userService::withdraw);
    }

    // 매번 DB 에서 새로 읽은 잔액
    private int balance() {
        return userRepository.findById(userId).orElseThrow().getCredits();
    }

    // 이력 합계
    private long ledgerSum() {
        return creditLedgerRepository.sumDeltaByUserId(userId);
    }

    @Test
    void 가입하면_100_크레딧과_가입_이력이_생긴다() {
        assertThat(balance()).isEqualTo(User.SIGNUP_CREDITS);
        assertThat(ledgerSum()).isEqualTo(User.SIGNUP_CREDITS);
    }

    @Test
    void 사용하면_잔액이_줄고_이력_합계와_같다() {
        creditService.use(userId, CreditLedger.Reason.COVER, CreditService.COVER_COST);
        creditService.use(userId, CreditLedger.Reason.SUMMARY, CreditService.SUMMARY_COST);

        assertThat(balance()).isEqualTo(100 - 10 - 1);
        assertThat(ledgerSum()).isEqualTo(balance());
    }

    @Test
    void 잔액이_부족하면_429_예외이고_잔액과_이력은_그대로() {
        assertThatThrownBy(() -> creditService.use(userId, CreditLedger.Reason.COVER, 101))
                .isInstanceOf(UsageLimitExceededException.class);

        assertThat(balance()).isEqualTo(100);
        assertThat(ledgerSum()).isEqualTo(100);
    }

    @Test
    void 잔액을_딱_맞게_쓰면_0_이_되고_그_다음은_부족() {
        creditService.use(userId, CreditLedger.Reason.COVER, 100);

        assertThat(balance()).isZero();
        assertThatThrownBy(() -> creditService.use(userId, CreditLedger.Reason.SUMMARY, 1))
                .isInstanceOf(UsageLimitExceededException.class);
    }

    @Test
    void 환불하면_되돌아오고_이력에_환불_행이_남는다() {
        Long used = creditService.use(userId, CreditLedger.Reason.COVER, CreditService.COVER_COST);

        creditService.refund(used);

        assertThat(balance()).isEqualTo(100);
        assertThat(ledgerSum()).isEqualTo(100); // +100 가입, -10 사용, +10 환불
    }

    @Test
    void 같은_사용을_두_번_환불할_수_없다() {
        Long used = creditService.use(userId, CreditLedger.Reason.COVER, CreditService.COVER_COST);
        creditService.refund(used);

        // refund_of UNIQUE 제약이 막음 -> 잔액 증가도 같은 트랜잭션이라 함께 롤백
        assertThatThrownBy(() -> creditService.refund(used))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(balance()).isEqualTo(100);
        assertThat(ledgerSum()).isEqualTo(100);
    }

    @Test
    void 회원_엔티티를_수정해_저장해도_그_사이_차감된_잔액을_되돌리지_않는다() {
        // 비밀번호 변경처럼 회원을 읽고 -> (그 사이 다른 요청이 크레딧 차감) -> 다른 필드를 고쳐 커밋하는 상황
        TransactionTemplate outer = new TransactionTemplate(transactionManager);
        TransactionTemplate inner = new TransactionTemplate(transactionManager);
        inner.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW); // 다른 요청처럼 따로 커밋

        outer.executeWithoutResult(status -> {
            User user = userRepository.findById(userId).orElseThrow(); // 이 시점 잔액 100 을 읽음

            inner.executeWithoutResult(s ->
                    creditService.use(userId, CreditLedger.Reason.COVER, CreditService.COVER_COST)); // 90 으로 커밋

            user.setPasswordHash("changed-hash"); // 다른 필드만 수정 -> 커밋 시 UPDATE
        });

        assertThat(balance()).isEqualTo(90);        // 100 으로 되돌아가면 안 됨
        assertThat(ledgerSum()).isEqualTo(balance());
    }

    @Test
    void 동시에_여러_번_사용해도_잔액이_음수가_되거나_덮어써지지_않는다() throws Exception {
        // 100 크레딧으로 10 크레딧짜리 요청 15개를 동시에 -> 정확히 10개만 성공해야 함
        int requests = 15;
        ExecutorService pool = Executors.newFixedThreadPool(requests);
        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int i = 0; i < requests; i++) {
            tasks.add(() -> {
                try {
                    creditService.use(userId, CreditLedger.Reason.COVER, CreditService.COVER_COST);
                    return true;
                } catch (UsageLimitExceededException e) {
                    return false;
                }
            });
        }

        int succeeded = 0;
        for (Future<Boolean> result : pool.invokeAll(tasks)) {
            if (result.get()) succeeded++;
        }
        pool.shutdown();

        assertThat(succeeded).isEqualTo(10);
        assertThat(balance()).isZero();
        assertThat(ledgerSum()).isZero();
    }
}
