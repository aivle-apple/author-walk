package com.aivle.bookapp.service;

import com.aivle.bookapp.client.OpenAIClient;
import com.aivle.bookapp.domain.CreditLedger;
import com.aivle.bookapp.domain.User;
import com.aivle.bookapp.dto.BookAnalysisRequest;
import com.aivle.bookapp.dto.BookAnalysisResponse;
import com.aivle.bookapp.dto.ContentCoverGenerationRequest;
import com.aivle.bookapp.dto.CoverGenerationRequest;
import com.aivle.bookapp.dto.CoverGenerationResponse;
import com.aivle.bookapp.exception.ExternalApiConnectException;
import com.aivle.bookapp.exception.ExternalApiErrorException;
import com.aivle.bookapp.exception.ExternalApiRejectedException;
import com.aivle.bookapp.exception.InvalidCoverImageException;
import com.aivle.bookapp.exception.PromptLengthExceededException;
import com.aivle.bookapp.utils.image.CoverUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.function.Supplier;

/**
 * AI 작품 분석, 표지 생성
 *
 * 일반 회원은 크레딧을 먼저 차감하고 OpenAI 를 호출하며, 실패하면 환불합니다. 관리자는 차감하지 않습니다.
 *
 * 이 클래스에는 @Transactional 을 붙이지 않습니다.
 * 붙일시 CreditService 의 차감이 바깥 트랜잭션에 합류해 바로 커밋되지 않고,
 * OpenAI 를 기다리는 수십 초 동안 트랜잭션과 DB 커넥션을 붙잡게 됩니다.
 * 차감과 환불은 CreditService 에서 각자 트랜잭션으로 커밋하고, 실패 시 환불은 보상 트랜잭션으로 처리합니다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BookAiService {

    private final UserService userService;
    private final CoverUtil coverUtil;
    private final OpenAIClient openAIClient;
    private final CreditService creditService;

    // BOOK-07 작품 요약 및 분석 (일반 회원 SUMMARY_COST 차감)
    public BookAnalysisResponse analyze(
            String userId, BookAnalysisRequest request) {

        User user = userService.findAuthenticatedUser(userId);

        return withCredits(user, CreditLedger.Reason.SUMMARY, CreditService.SUMMARY_COST, () ->
                validateAnalysis(openAIClient.analyzeBook(
                        request.getTitle(),
                        request.getContent()
                )));
    }

    // BOOK-08 AI 표지 생성 (일반 회원 COVER_COST 차감)
    public CoverGenerationResponse generateCover(
            String userId, CoverGenerationRequest request) {

        User user = userService.findAuthenticatedUser(userId);

        return withCredits(user, CreditLedger.Reason.COVER, CreditService.COVER_COST, () ->
                validateGeneratedCover(openAIClient.generateCover(
                        request.getTitle(),
                        request.getAuthor(),
                        null,
                        request.getGenre(),
                        request.getSummary(),
                        request.getQuality()
                )));
    }

    // 본문으로 바로 AI 표지 생성 (요약 단계 없이 한 번에, 일반 회원 COVER_CONTENT_COST 차감)
    public CoverGenerationResponse generateCoverFromContent(
            String userId, ContentCoverGenerationRequest request) {

        User user = userService.findAuthenticatedUser(userId);

        return withCredits(user, CreditLedger.Reason.COVER_CONTENT, CreditService.COVER_CONTENT_COST, () ->
                validateGeneratedCover(openAIClient.generateCover(
                        request.getTitle(),
                        request.getAuthor(),
                        request.getContent(), // content 가 있으면 genre, summary 는 쓰지 않음
                        null,
                        null,
                        request.getQuality()
                )));
    }

    /**
     * 크레딧 차감 -> AI 호출 -> 실패하면 환불
     *
     * 1. 차감 (트랜잭션 1, 바로 커밋). 잔액이 부족하면 429 를 던지고 AI 는 호출하지 않음
     * 2. AI 호출과 응답 검증 (트랜잭션 밖)
     * 3. 2 에서 예외가 나면 환불 (트랜잭션 2, 보상) 후 원래 예외를 그대로 던짐
     *
     * 환불 정책 : 결과를 받지 못하면 원인과 관계없이 전부 환불, 결과를 받으면 사용 (결과가 마음에 들지 않는 취소는 없음)
     * - OpenAI 과금이 없는 실패 : 오류 상태 응답 (키 오류 401 등), 연결 실패, 호출 전 프롬프트 길이 초과
     * - OpenAI 과금이 있을 수 있는 실패 : 응답 대기 시간 초과, 응답 검증 실패 -> 사용자 잘못이 아니므로 환불하고 로그로 구분
     * - 알려진 한계 : 차감 후 환불 전에 서버 프로세스가 종료되면 환불이 실행되지 않음 (이력의 사용 행으로 확인 가능)
     *
     * @param aiCall AI 호출 + 응답 검증
     */
    private <T> T withCredits(User user, CreditLedger.Reason reason, int cost, Supplier<T> aiCall) {

        // 관리자는 차감 없이 호출
        if (user.getRole() == User.Role.ADMIN) {
            return aiCall.get();
        }

        Long usedLedgerId = creditService.use(user.getUserId(), reason, cost);

        try {
            return aiCall.get();
        } catch (RuntimeException aiError) {
            try {
                creditService.refund(usedLedgerId);
                log.info("AI 실패로 크레딧 환불 : user={}, reason={}, cost={}, openAiBilled={}",
                        user.getUserId(), reason, cost, mayBeBilled(aiError) ? "가능" : "없음");
            } catch (RuntimeException refundError) {
                // 환불까지 실패하면 원래 오류에 붙여 두고 로그로 남김 (이력의 사용 행으로 나중에 수동 환불 가능)
                aiError.addSuppressed(refundError);
                log.error("AI 크레딧 환불 실패 : user={}, ledgerId={}", user.getUserId(), usedLedgerId, refundError);
            }
            throw aiError;
        }
    }

    // OpenAI 가 요청을 처리했을 수 있는 실패인지 (환불했지만 OpenAI 비용은 나갔을 수 있음)
    private static boolean mayBeBilled(RuntimeException e) {
        boolean notBilled = e instanceof ExternalApiRejectedException    // 오류 상태 응답
                || e instanceof ExternalApiConnectException              // 연결 실패
                || e instanceof PromptLengthExceededException;           // 호출 전 차단
        return !notBilled;
    }

    private CoverGenerationResponse validateGeneratedCover(
            String coverImageDataUrl) {

        if (coverImageDataUrl == null ||
                !coverImageDataUrl.startsWith("data:image/png;base64,")) {
            throw new ExternalApiErrorException(
                    "잘못된 AI 표지 이미지 형식입니다.");
        }

        try {
            coverUtil.validateCover(coverImageDataUrl);
        } catch (InvalidCoverImageException e) {
            throw new ExternalApiErrorException(
                    "생성된 표지 이미지가 유효하지 않습니다.", e);
        }

        return new CoverGenerationResponse(coverImageDataUrl);
    }

    private BookAnalysisResponse validateAnalysis(
            BookAnalysisResponse response) {

        if (response == null) {
            throw new ExternalApiErrorException(
                    "작품 분석 응답이 비어 있습니다.");
        }

        validateText(response.getGenre(), 100, "장르");
        validateText(response.getIntroduction(), 500, "작품 소개");
        validateText(response.getSummary(), 2000, "요약");

        List<String> warnings = response.getWarnings();

        if (warnings == null) {
            warnings = List.of();
        }

        if (warnings.size() > 5) {
            throw new ExternalApiErrorException(
                    "주의 사항은 최대 5개까지 허용됩니다.");
        }

        for (String warning : warnings) {
            validateText(warning, 300, "주의 사항");
        }

        return new BookAnalysisResponse(
                response.getGenre(),
                response.getIntroduction(),
                response.getSummary(),
                warnings
        );
    }

    private void validateText(
            String text, int maxLength, String fieldName) {

        if (text == null || text.isBlank()) {
            throw new ExternalApiErrorException(
                    fieldName + " 값이 비어 있습니다.");
        }

        if (text.length() > maxLength) {
            throw new ExternalApiErrorException(
                    fieldName + "의 최대 길이를 초과했습니다.");
        }
    }
}