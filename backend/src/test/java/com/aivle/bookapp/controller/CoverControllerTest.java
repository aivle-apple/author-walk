package com.aivle.bookapp.controller;

import com.aivle.bookapp.storage.CoverStorage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 표지 조회 (GET /covers/{uuid}/{file}) 테스트
 *
 * 임시 폴더를 표지 폴더로 지정하고, 실제 LocalCoverStorage 로 파일을 만든 뒤 조회합니다.
 * 저장 -> 읽기 -> 컨트롤러 -> WebConfig 인터셉터 (nosniff) 까지 한 번에 확인합니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS) // 표지 폴더 설정이 다른 테스트로 새지 않게 컨텍스트 폐기
class CoverControllerTest {

    // 테스트 동안만 존재하는 폴더, 끝나면 JUnit 이 지움
    @TempDir
    static Path tempDir;

    // 스프링이 뜨기 전에 설정값 바꾸기
    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("app.covers.dir", () -> tempDir.toString());                  // 표지 폴더 -> 임시 폴더
        registry.add("spring.datasource.url", () -> "jdbc:h2:mem:cover-controller-test"); // 다른 테스트와 DB 분리
    }

    @Autowired
    MockMvc mockMvc;

    // 기본값 (local) 이라 LocalCoverStorage 가 주입됨
    @Autowired
    CoverStorage coverStorage;

    // 진짜 이미지일 필요 없음, 컨트롤러는 내용을 보지 않고 그대로 전달
    private static final byte[] PNG_BYTES = "png-bytes".getBytes(StandardCharsets.UTF_8);
    private static final byte[] WEBP_BYTES = "webp-bytes".getBytes(StandardCharsets.UTF_8);

    // 테스트마다 새 uuid 로 저장해서 서로 영향 없게
    private String saveCover() throws Exception {
        String uuid = UUID.randomUUID().toString(); // randomUUID 는 v4 라 COVER_PATTERN 정규식 통과
        coverStorage.save(uuid, PNG_BYTES, WEBP_BYTES);
        return uuid;
    }

    @Test
    void 저장된_썸네일은_webp_와_1년_캐시로_응답() throws Exception {
        String uuid = saveCover();

        mockMvc.perform(get("/covers/" + uuid + "/thumbnail.webp"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/webp"))
                .andExpect(header().string("Cache-Control", "max-age=31536000, public, immutable"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff")) // WebConfig 인터셉터가 그대로 붙는지
                .andExpect(content().bytes(WEBP_BYTES));                          // 저장한 바이트 그대로
    }

    @Test
    void 저장된_원본은_png_로_응답() throws Exception {
        String uuid = saveCover();

        mockMvc.perform(get("/covers/" + uuid + "/original.png"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(content().bytes(PNG_BYTES));
    }

    @Test
    void 저장되지_않은_표지는_404() throws Exception {
        String uuid = UUID.randomUUID().toString(); // 형식은 맞지만 파일은 없음

        mockMvc.perform(get("/covers/" + uuid + "/thumbnail.webp"))
                .andExpect(status().isNotFound());
    }

    @Test
    void 정규식에_맞지_않는_주소는_404() throws Exception {
        // uuid 형식 아님 -> 컨트롤러까지 오지 않고 Spring 매핑 단계에서 404
        mockMvc.perform(get("/covers/abc/original.png"))
                .andExpect(status().isNotFound());

        // 허용 목록에 없는 파일 이름
        mockMvc.perform(get("/covers/" + UUID.randomUUID() + "/secret.txt"))
                .andExpect(status().isNotFound());
    }
}
