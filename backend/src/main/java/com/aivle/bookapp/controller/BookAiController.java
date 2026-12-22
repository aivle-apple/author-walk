package com.aivle.bookapp.controller;

import com.aivle.bookapp.auth.LoginUser;
import com.aivle.bookapp.dto.BookAnalysisRequest;
import com.aivle.bookapp.dto.BookAnalysisResponse;
import com.aivle.bookapp.dto.ContentCoverGenerationRequest;
import com.aivle.bookapp.dto.CoverGenerationRequest;
import com.aivle.bookapp.dto.CoverGenerationResponse;
import com.aivle.bookapp.service.BookAiService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/books")
@RequiredArgsConstructor
public class BookAiController {
    private final BookAiService bookAiService;

    // BOOK-07 작품 요약 및 분석 (로그인 필수, 작품 ID 없이 호출)
    @PostMapping("/summary")
    public BookAnalysisResponse analyzeBook(@LoginUser String userId,
                                            @Valid @RequestBody BookAnalysisRequest request) {
        return bookAiService.analyze(userId, request);
    }

    // BOOK-08 AI 표지 생성 (로그인 + 생성 권한 필수, 결과는 미리보기만 반환)
    @PostMapping("/cover/generate")
    public CoverGenerationResponse generateCover(@LoginUser String userId,
                                                 @Valid @RequestBody CoverGenerationRequest request) {
        return bookAiService.generateCover(userId, request);
    }

    // 본문으로 바로 AI 표지 생성 (로그인 필수, 본문 30,000자 이하, 결과는 미리보기만 반환)
    @PostMapping("/cover/generate-from-content")
    public CoverGenerationResponse generateCoverFromContent(@LoginUser String userId,
                                                            @Valid @RequestBody ContentCoverGenerationRequest request) {
        return bookAiService.generateCoverFromContent(userId, request);
    }
}
