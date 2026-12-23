package com.aivle.bookapp.credit;

import com.aivle.bookapp.dto.ContentCoverGenerationRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 본문 바로 생성 요청의 본문 길이 검증
 *
 * 컨트롤러의 @Valid 가 서비스 호출 전에 막으므로, 이 검증에 걸리면 크레딧도 차감되지 않습니다.
 */
class ContentCoverGenerationRequestTest {

    static ValidatorFactory factory;
    static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    // 필드에 setter 가 없어 테스트에서만 값을 직접 넣음 (실제로는 JSON 역직렬화가 채움)
    private static ContentCoverGenerationRequest request(String content) {
        ContentCoverGenerationRequest request = new ContentCoverGenerationRequest();
        ReflectionTestUtils.setField(request, "title", "작가의 산책");
        ReflectionTestUtils.setField(request, "author", "테스트 작가");
        ReflectionTestUtils.setField(request, "content", content);
        return request;
    }

    private static Set<String> invalidFields(ContentCoverGenerationRequest request) {
        return validator.validate(request).stream()
                .map(ConstraintViolation::getPropertyPath)
                .map(Object::toString)
                .collect(java.util.stream.Collectors.toSet());
    }

    @Test
    void 본문이_상한과_같으면_통과() {
        String content = "가".repeat(ContentCoverGenerationRequest.MAX_CONTENT_LENGTH);

        assertThat(invalidFields(request(content))).isEmpty();
    }

    @Test
    void 본문이_상한을_넘으면_content_오류() {
        String content = "가".repeat(ContentCoverGenerationRequest.MAX_CONTENT_LENGTH + 1);

        assertThat(invalidFields(request(content))).containsExactly("content");
    }

    @Test
    void 본문이_없으면_content_오류() {
        assertThat(invalidFields(request(null))).containsExactly("content");
    }
}
