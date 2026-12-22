package com.aivle.bookapp.dto;

import com.aivle.bookapp.utils.validation.NoInvisibleChars;
import com.aivle.bookapp.utils.validation.NoZalgo;
import com.aivle.bookapp.utils.validation.NotVisuallyBlank;
import com.aivle.bookapp.utils.validation.SafeTitle;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 본문으로 바로 AI 표지 생성 요청 (요약 단계 없이 한 번에)
@Getter
@NoArgsConstructor
public class ContentCoverGenerationRequest {

    // 이미지 프롬프트 상한 32,000자에서 안내 문구와 JSON 이스케이프 여유분을 뺀 값
    public static final int MAX_CONTENT_LENGTH = 30_000;

    // BOOK-03 작품 제목 규칙과 동일
    @SafeTitle
    private String title;

    // BOOK-03 작가명 규칙과 동일
    @NotNull(message = "저자는 필수입니다.")
    @NotVisuallyBlank
    @NoInvisibleChars
    @NoZalgo
    @Pattern(regexp = "\\X{2,15}", message = "작가명은 2~15자여야 합니다.")
    private String author;

    // BOOK-03 작품 본문 규칙 + 이미지 프롬프트 길이 상한 (넘으면 크레딧 차감 전에 400)
    @NotNull(message = "본문은 필수입니다.")
    @NotVisuallyBlank
    @NoInvisibleChars(allowNewlines = true)
    @NoZalgo
    @Size(max = MAX_CONTENT_LENGTH,
            message = "본문이 30,000자를 넘으면 바로 생성할 수 없습니다. 장르·요약으로 생성해 주세요.")
    private String content;

    // 선택 값, 없으면 서버 기본값 medium 사용
    @Pattern(regexp = "low|medium|high|auto",
            message = "품질은 low, medium, high, auto 중 하나여야 합니다.")
    private String quality;
}
