package com.aivle.bookapp.Book;

import com.aivle.bookapp.client.OpenAIClient;
import com.aivle.bookapp.domain.CreditLedger;
import com.aivle.bookapp.domain.User;
import com.aivle.bookapp.dto.BookAnalysisRequest;
import com.aivle.bookapp.dto.BookAnalysisResponse;
import com.aivle.bookapp.dto.ContentCoverGenerationRequest;
import com.aivle.bookapp.dto.CoverGenerationRequest;
import com.aivle.bookapp.dto.CoverGenerationResponse;
import com.aivle.bookapp.exception.*;
import com.aivle.bookapp.service.BookAiService;
import com.aivle.bookapp.service.CreditService;
import com.aivle.bookapp.service.UserService;
import com.aivle.bookapp.utils.image.CoverUtil;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookAiServiceTest {

    @Mock
    private UserService userService;

    @Mock
    private CoverUtil coverUtil;

    @Mock
    private OpenAIClient openAIClient;

    @Mock
    private CreditService creditService;

    @InjectMocks
    private BookAiService bookAiService;

    private BookAnalysisRequest analysisRequest;
    private CoverGenerationRequest coverRequest;

    private static final String USER_ID = "testUser";
    private static final String TITLE = "작가의 산책";
    private static final String CONTENT = "작가가 여행을 떠나는 이야기";
    private static final String AUTHOR = "테스트 작가";
    private static final String GENRE = "판타지";
    private static final String INTRODUCTION = "새로운 세상을 만나는 이야기";
    private static final String SUMMARY = "작가의 모험과 성장";
    private static final String COVER_DATA_URL =
            "data:image/png;base64,dGVzdA==";

    @BeforeEach
    void setUp() {
        analysisRequest = mock(BookAnalysisRequest.class);
        coverRequest = mock(CoverGenerationRequest.class);

        // 기본은 관리자 (크레딧 차감 없음). 크레딧 테스트는 asUser() 로 일반 회원으로 바꿈
        User admin = mock(User.class);
        lenient().when(admin.getRole()).thenReturn(User.Role.ADMIN);
        lenient().when(userService.findAuthenticatedUser(USER_ID)).thenReturn(admin);
    }

    // ============================
    // BOOK-07 작품 요약 및 분석
    // ============================

    private void mockAnalysis(BookAnalysisResponse response) {
        when(analysisRequest.getTitle()).thenReturn(TITLE);
        when(analysisRequest.getContent()).thenReturn(CONTENT);

        when(openAIClient.analyzeBook(TITLE, CONTENT))
                .thenReturn(response);
    }

    @Test
    @DisplayName("작품 분석 성공")
    void analyzeSuccessTest() {
        mockAnalysis(new BookAnalysisResponse(
                GENRE,
                INTRODUCTION,
                SUMMARY,
                List.of("주의 사항")
        ));

        BookAnalysisResponse result =
                bookAiService.analyze(USER_ID, analysisRequest);

        assertEquals(GENRE, result.getGenre());
        assertEquals(INTRODUCTION, result.getIntroduction());
        assertEquals(SUMMARY, result.getSummary());
        assertEquals(List.of("주의 사항"), result.getWarnings());

        verify(userService).findAuthenticatedUser(USER_ID);
        verify(openAIClient).analyzeBook(TITLE, CONTENT);
    }

    @Test
    @DisplayName("분석 응답이 null이면 예외 발생")
    void nullAnalysisTest() {
        mockAnalysis(null);

        assertThrows(ExternalApiErrorException.class,
                () -> bookAiService.analyze(
                        USER_ID, analysisRequest));
    }

    @Test
    @DisplayName("주의 사항이 없으면 빈 리스트 반환")
    void emptyWarningsTest() {
        mockAnalysis(new BookAnalysisResponse(
                GENRE, INTRODUCTION, SUMMARY, List.of()
        ));

        BookAnalysisResponse result =
                bookAiService.analyze(USER_ID, analysisRequest);

        assertNotNull(result.getWarnings());
        assertTrue(result.getWarnings().isEmpty());
    }

    @Test
    @DisplayName("주의 사항이 null이면 빈 리스트 반환")
    void nullWarningsTest() {
        mockAnalysis(new BookAnalysisResponse(
                GENRE, INTRODUCTION, SUMMARY, null
        ));

        BookAnalysisResponse result =
                bookAiService.analyze(USER_ID, analysisRequest);

        assertNotNull(result.getWarnings());
        assertTrue(result.getWarnings().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"genre", "introduction", "summary"})
    @DisplayName("필수 분석 응답 필드 누락 시 예외 발생")
    void missingAnalysisFieldTest(String field) {
        mockAnalysis(new BookAnalysisResponse(
                field.equals("genre") ? null : GENRE,
                field.equals("introduction") ? null : INTRODUCTION,
                field.equals("summary") ? null : SUMMARY,
                List.of()
        ));

        assertThrows(ExternalApiErrorException.class,
                () -> bookAiService.analyze(
                        USER_ID, analysisRequest));
    }

    @Test
    @DisplayName("분석 응답이 공백이면 예외 발생")
    void blankAnalysisFieldTest() {
        mockAnalysis(new BookAnalysisResponse(
                "   ", INTRODUCTION, SUMMARY, List.of()
        ));

        assertThrows(ExternalApiErrorException.class,
                () -> bookAiService.analyze(
                        USER_ID, analysisRequest));
    }

    @Test
    @DisplayName("장르가 100자를 초과하면 예외 발생")
    void genreLengthExceededTest() {
        mockAnalysis(new BookAnalysisResponse(
                "가".repeat(101),
                INTRODUCTION,
                SUMMARY,
                List.of()
        ));

        assertThrows(ExternalApiErrorException.class,
                () -> bookAiService.analyze(
                        USER_ID, analysisRequest));
    }

    @Test
    @DisplayName("작품 소개가 500자를 초과하면 예외 발생")
    void introductionLengthExceededTest() {
        mockAnalysis(new BookAnalysisResponse(
                GENRE,
                "가".repeat(501),
                SUMMARY,
                List.of()
        ));

        assertThrows(ExternalApiErrorException.class,
                () -> bookAiService.analyze(
                        USER_ID, analysisRequest));
    }

    @Test
    @DisplayName("요약이 2000자를 초과하면 예외 발생")
    void summaryLengthExceededTest() {
        mockAnalysis(new BookAnalysisResponse(
                GENRE,
                INTRODUCTION,
                "가".repeat(2001),
                List.of()
        ));

        assertThrows(ExternalApiErrorException.class,
                () -> bookAiService.analyze(
                        USER_ID, analysisRequest));
    }

    @Test
    @DisplayName("주의 사항이 5개를 초과하면 예외 발생")
    void warningsCountExceededTest() {
        mockAnalysis(new BookAnalysisResponse(
                GENRE,
                INTRODUCTION,
                SUMMARY,
                List.of("1", "2", "3", "4", "5", "6")
        ));

        assertThrows(ExternalApiErrorException.class,
                () -> bookAiService.analyze(
                        USER_ID, analysisRequest));
    }

    @Test
    @DisplayName("주의 사항이 300자를 초과하면 예외 발생")
    void warningLengthExceededTest() {
        mockAnalysis(new BookAnalysisResponse(
                GENRE,
                INTRODUCTION,
                SUMMARY,
                List.of("가".repeat(301))
        ));

        assertThrows(ExternalApiErrorException.class,
                () -> bookAiService.analyze(
                        USER_ID, analysisRequest));
    }

    @Test
    @DisplayName("분석 응답이 최대 허용 길이와 같으면 성공")
    void analysisBoundaryTest() {
        mockAnalysis(new BookAnalysisResponse(
                "가".repeat(100),
                "가".repeat(500),
                "가".repeat(2000),
                List.of(
                        "가".repeat(300),
                        "나", "다", "라", "마"
                )
        ));

        assertDoesNotThrow(
                () -> bookAiService.analyze(
                        USER_ID, analysisRequest));
    }

    // ============================
    // BOOK-08 AI 표지 생성
    // ============================

    private void mockCoverRequest() {
        // 회원은 setUp 의 기본값 (관리자)

        when(coverRequest.getTitle()).thenReturn(TITLE);
        when(coverRequest.getAuthor()).thenReturn(AUTHOR);
        when(coverRequest.getGenre()).thenReturn(GENRE);
        when(coverRequest.getSummary()).thenReturn(SUMMARY);
        when(coverRequest.getQuality()).thenReturn("medium");
    }

    private void mockCover(String dataUrl) {
        mockCoverRequest();

        when(openAIClient.generateCover(
                TITLE, AUTHOR, null, GENRE, SUMMARY, "medium"
        )).thenReturn(dataUrl);
    }

    @Test
    @DisplayName("AI 표지 생성 성공")
    void generateCoverSuccessTest() {
        mockCover(COVER_DATA_URL);

        CoverGenerationResponse result =
                bookAiService.generateCover(USER_ID, coverRequest);

        assertEquals(
                COVER_DATA_URL,
                result.getCoverImageDataUrl()
        );

        verify(userService).findAuthenticatedUser(USER_ID);
        verify(coverUtil).validateCover(COVER_DATA_URL);
    }

    @Test
    @DisplayName("생성된 표지 응답이 null이면 예외 발생")
    void nullCoverTest() {
        mockCover(null);

        assertThrows(ExternalApiErrorException.class,
                () -> bookAiService.generateCover(
                        USER_ID, coverRequest));

        verifyNoInteractions(coverUtil);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "invalid-image",
            "data:image/jpeg;base64,dGVzdA==",
            "data:image/webp;base64,dGVzdA=="
    })
    @DisplayName("PNG Data URL 형식이 아니면 예외 발생")
    void invalidCoverFormatTest(String dataUrl) {
        mockCover(dataUrl);

        assertThrows(ExternalApiErrorException.class,
                () -> bookAiService.generateCover(
                        USER_ID, coverRequest));

        verifyNoInteractions(coverUtil);
    }

    @Test
    @DisplayName("생성 이미지 유효성 검증 실패 시 외부 API 예외 발생")
    void invalidCoverImageTest() {
        mockCover(COVER_DATA_URL);

        doThrow(InvalidCoverImageException.class)
                .when(coverUtil).validateCover(COVER_DATA_URL);

        assertThrows(ExternalApiErrorException.class,
                () -> bookAiService.generateCover(
                        USER_ID, coverRequest));
    }

    // ============================
    // 인증 및 외부 API 예외
    // ============================

    @Test
    @DisplayName("미인증 회원의 작품 분석 요청 거부")
    void unauthorizedAnalysisTest() {
        when(userService.findAuthenticatedUser(USER_ID))
                .thenThrow(AuthenticationRequiredException.class);

        assertThrows(AuthenticationRequiredException.class,
                () -> bookAiService.analyze(
                        USER_ID, analysisRequest));

        verifyNoInteractions(openAIClient);
    }

    @Test
    @DisplayName("미인증 회원의 표지 생성 요청 거부")
    void unauthorizedCoverTest() {
        when(userService.findAuthenticatedUser(USER_ID))
                .thenThrow(AuthenticationRequiredException.class);

        assertThrows(AuthenticationRequiredException.class,
                () -> bookAiService.generateCover(
                        USER_ID, coverRequest));

        verifyNoInteractions(openAIClient, coverUtil);
    }

    @Test
    @DisplayName("작품 분석 외부 API 오류 전달")
    void analysisApiErrorTest() {
        when(analysisRequest.getTitle()).thenReturn(TITLE);
        when(analysisRequest.getContent()).thenReturn(CONTENT);

        when(openAIClient.analyzeBook(TITLE, CONTENT))
                .thenThrow(ExternalApiErrorException.class);

        assertThrows(ExternalApiErrorException.class,
                () -> bookAiService.analyze(
                        USER_ID, analysisRequest));
    }

    @Test
    @DisplayName("작품 분석 외부 API 타임아웃 전달")
    void analysisTimeoutTest() {
        when(analysisRequest.getTitle()).thenReturn(TITLE);
        when(analysisRequest.getContent()).thenReturn(CONTENT);

        when(openAIClient.analyzeBook(TITLE, CONTENT))
                .thenThrow(ExternalApiTimeoutException.class);

        assertThrows(ExternalApiTimeoutException.class,
                () -> bookAiService.analyze(
                        USER_ID, analysisRequest));
    }

    @Test
    @DisplayName("표지 생성 외부 API 오류 전달")
    void coverApiErrorTest() {
        mockCoverRequest();

        when(openAIClient.generateCover(
                TITLE, AUTHOR, null, GENRE, SUMMARY, "medium"
        )).thenThrow(ExternalApiErrorException.class);

        assertThrows(ExternalApiErrorException.class,
                () -> bookAiService.generateCover(
                        USER_ID, coverRequest));

        verifyNoInteractions(coverUtil);
    }

    @Test
    @DisplayName("표지 생성 외부 API 타임아웃 전달")
    void coverTimeoutTest() {
        mockCoverRequest();

        when(openAIClient.generateCover(
                TITLE, AUTHOR, null, GENRE, SUMMARY, "medium"
        )).thenThrow(ExternalApiTimeoutException.class);

        assertThrows(ExternalApiTimeoutException.class,
                () -> bookAiService.generateCover(
                        USER_ID, coverRequest));

        verifyNoInteractions(coverUtil);
    }

    // ============================
    // AI 크레딧 (일반 회원 차감, 실패 시 환불)
    // ============================

    private static final Long LEDGER_ID = 7L;

    // 일반 회원으로 바꾸고, 차감 성공 시 사용 이력 ID 반환
    private void asUser() {
        User user = mock(User.class);
        when(user.getRole()).thenReturn(User.Role.USER);
        when(user.getUserId()).thenReturn(USER_ID);
        when(userService.findAuthenticatedUser(USER_ID)).thenReturn(user);
        lenient().when(creditService.use(eq(USER_ID), any(), anyInt())).thenReturn(LEDGER_ID);
    }

    @Test
    @DisplayName("관리자는 크레딧을 차감하지 않음")
    void adminUsesNoCreditsTest() {
        mockCover(COVER_DATA_URL);

        bookAiService.generateCover(USER_ID, coverRequest);

        verifyNoInteractions(creditService);
    }

    @Test
    @DisplayName("일반 회원의 표지 생성 성공 시 10 크레딧 사용, 환불 없음")
    void userCoverUsesCreditsTest() {
        mockCover(COVER_DATA_URL);
        asUser();

        bookAiService.generateCover(USER_ID, coverRequest);

        verify(creditService).use(USER_ID, CreditLedger.Reason.COVER, CreditService.COVER_COST);
        verify(creditService, never()).refund(any());
    }

    @Test
    @DisplayName("일반 회원의 작품 분석 성공 시 1 크레딧 사용")
    void userAnalysisUsesCreditsTest() {
        mockAnalysis(new BookAnalysisResponse(GENRE, INTRODUCTION, SUMMARY, List.of()));
        asUser();

        bookAiService.analyze(USER_ID, analysisRequest);

        verify(creditService).use(USER_ID, CreditLedger.Reason.SUMMARY, CreditService.SUMMARY_COST);
        verify(creditService, never()).refund(any());
    }

    @Test
    @DisplayName("크레딧이 부족하면 429 를 던지고 OpenAI 를 호출하지 않음")
    void insufficientCreditsTest() {
        asUser();
        when(creditService.use(USER_ID, CreditLedger.Reason.COVER, CreditService.COVER_COST))
                .thenThrow(new UsageLimitExceededException("크레딧이 부족합니다."));

        assertThrows(UsageLimitExceededException.class,
                () -> bookAiService.generateCover(USER_ID, coverRequest));

        verifyNoInteractions(openAIClient, coverUtil);
        verify(creditService, never()).refund(any());
    }

    @Test
    @DisplayName("OpenAI 가 거절하면 (키 오류 등) 환불하고 원래 예외를 던짐")
    void rejectedRefundsTest() {
        mockCoverRequest();
        asUser();
        when(openAIClient.generateCover(TITLE, AUTHOR, null, GENRE, SUMMARY, "medium"))
                .thenThrow(new ExternalApiRejectedException("OpenAI 응답 오류 : 401 UNAUTHORIZED"));

        assertThrows(ExternalApiRejectedException.class,
                () -> bookAiService.generateCover(USER_ID, coverRequest));

        verify(creditService).refund(LEDGER_ID);
    }

    @Test
    @DisplayName("응답 대기 시간 초과도 환불")
    void timeoutRefundsTest() {
        asUser();
        when(analysisRequest.getTitle()).thenReturn(TITLE);
        when(analysisRequest.getContent()).thenReturn(CONTENT);
        when(openAIClient.analyzeBook(TITLE, CONTENT))
                .thenThrow(new ExternalApiTimeoutException("OpenAI 응답 시간 초과"));

        assertThrows(ExternalApiTimeoutException.class,
                () -> bookAiService.analyze(USER_ID, analysisRequest));

        verify(creditService).refund(LEDGER_ID);
    }

    @Test
    @DisplayName("응답 검증 실패도 환불")
    void invalidResponseRefundsTest() {
        mockAnalysis(null); // 빈 응답 -> 검증 실패
        asUser();

        assertThrows(ExternalApiErrorException.class,
                () -> bookAiService.analyze(USER_ID, analysisRequest));

        verify(creditService).refund(LEDGER_ID);
    }

    @Test
    @DisplayName("환불까지 실패하면 원래 예외를 던지고 환불 오류는 suppressed 로 붙임")
    void refundFailureKeepsOriginalErrorTest() {
        mockAnalysis(null);
        asUser();
        doThrow(new IllegalStateException("DB 오류")).when(creditService).refund(LEDGER_ID);

        ExternalApiErrorException thrown = assertThrows(ExternalApiErrorException.class,
                () -> bookAiService.analyze(USER_ID, analysisRequest));

        assertEquals(1, thrown.getSuppressed().length);
        assertInstanceOf(IllegalStateException.class, thrown.getSuppressed()[0]);
    }

    // ============================
    // 본문으로 바로 표지 생성
    // ============================

    @Test
    @DisplayName("본문 바로 생성은 본문을 넘기고 장르·요약은 비우며, 일반 회원은 COVER_CONTENT 10 사용")
    void coverFromContentTest() {
        ContentCoverGenerationRequest contentRequest = mock(ContentCoverGenerationRequest.class);
        when(contentRequest.getTitle()).thenReturn(TITLE);
        when(contentRequest.getAuthor()).thenReturn(AUTHOR);
        when(contentRequest.getContent()).thenReturn(CONTENT);
        when(contentRequest.getQuality()).thenReturn("medium");
        when(openAIClient.generateCover(TITLE, AUTHOR, CONTENT, null, null, "medium"))
                .thenReturn(COVER_DATA_URL);
        asUser();

        CoverGenerationResponse result = bookAiService.generateCoverFromContent(USER_ID, contentRequest);

        assertEquals(COVER_DATA_URL, result.getCoverImageDataUrl());
        verify(creditService).use(USER_ID, CreditLedger.Reason.COVER_CONTENT, CreditService.COVER_CONTENT_COST);
        verify(creditService, never()).refund(any());
    }
}
