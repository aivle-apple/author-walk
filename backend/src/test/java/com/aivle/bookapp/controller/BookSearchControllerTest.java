package com.aivle.bookapp.controller;

import com.aivle.bookapp.domain.Book;
import com.aivle.bookapp.service.BookService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 작품 목록 요약 응답과 제목·본문 검색 (GET /books, GET /books/search) 테스트
 *
 * 테스트마다 다른 사람이 쓸 리 없는 무작위 단어(token)로 작품을 만들고 그 단어로 검색합니다.
 * 시드 데이터(data.sql)와 겹치지 않으므로 결과 개수를 정확히 확인할 수 있습니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional // 테스트가 끝나면 만든 작품을 롤백 (MockMvc 는 같은 스레드라 같은 트랜잭션 안에서 실행됨)
class BookSearchControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    BookService bookService;

    // 시드와 겹치지 않는 소문자 영문+숫자 단어 (예: qa1b2c3d4)
    private static String newToken() {
        return "q" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    // 시드의 admin 계정으로 작품 등록 후 id 반환
    private int saveBook(String title, String content) {
        Book book = new Book();
        book.setTitle(title);
        book.setAuthor("검색작가");
        book.setContent(content);
        return bookService.create(book, "admin").getId().intValue(); // JSON 숫자는 int 로 읽히므로 맞춰 둠
    }

    // ===== 목록 요약 응답 =====

    @Test
    void 목록_응답에는_본문이_없다() throws Exception {
        saveBook(newToken(), "목록에서는 보이면 안 되는 본문");

        mockMvc.perform(get("/books"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").exists())        // 요약 필드는 그대로
                .andExpect(jsonPath("$[*].content").doesNotExist()); // 어느 작품에도 content 없음
    }

    @Test
    void 상세_응답에는_본문이_있다() throws Exception {
        int id = saveBook(newToken(), "상세에서는 보여야 하는 본문");

        mockMvc.perform(get("/books/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("상세에서는 보여야 하는 본문"));
    }

    // ===== 검색 결과 =====

    @Test
    void 제목에_검색어가_있으면_찾는다() throws Exception {
        String token = newToken();
        int id = saveBook("제목에 " + token + " 포함", "본문에는 없음");

        mockMvc.perform(get("/books/search").param("keyword", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(id));
    }

    @Test
    void 본문에만_검색어가_있어도_찾고_응답에는_본문이_없다() throws Exception {
        String token = newToken();
        int id = saveBook("평범한 제목", "본문 깊숙이 " + token + " 이 숨어 있음");

        mockMvc.perform(get("/books/search").param("keyword", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].content").doesNotExist()); // 검색 결과도 요약 DTO
    }

    @Test
    void 대소문자를_구분하지_않는다() throws Exception {
        String token = newToken();
        int id = saveBook(token.toUpperCase(), "본문"); // 대문자로 저장

        mockMvc.perform(get("/books/search").param("keyword", token)) // 소문자로 검색
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(id));
    }

    @Test
    void 검색어_앞뒤_공백은_무시한다() throws Exception {
        String token = newToken();
        int id = saveBook(token, "본문");

        mockMvc.perform(get("/books/search").param("keyword", "  " + token + "  "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(id));
    }

    @Test
    void 검색어의_밑줄은_한_글자_와일드카드가_아니라_글자_그대로() throws Exception {
        String token = newToken();
        int underscore = saveBook(token + "_a", "본문");
        saveBook(token + "Xa", "본문"); // 이스케이프가 없으면 _ 가 X 와 맞아 함께 걸림

        mockMvc.perform(get("/books/search").param("keyword", token + "_a"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(underscore));
    }

    @Test
    void 검색어의_퍼센트는_여러_글자_와일드카드가_아니라_글자_그대로() throws Exception {
        String token = newToken();
        int percent = saveBook(token + "%b", "본문");
        saveBook(token + "XYZb", "본문"); // 이스케이프가 없으면 % 가 XYZ 와 맞아 함께 걸림

        mockMvc.perform(get("/books/search").param("keyword", token + "%b"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(percent));
    }

    @Test
    void 맞는_작품이_없으면_빈_배열() throws Exception {
        mockMvc.perform(get("/books/search").param("keyword", newToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    // ===== 검색어 검증 (400) =====

    @Test
    void 검색어가_없으면_400() throws Exception {
        mockMvc.perform(get("/books/search"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 검색어가_공백뿐이면_400() throws Exception {
        mockMvc.perform(get("/books/search").param("keyword", "   "))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 검색어가_전각_공백뿐이어도_400() throws Exception {
        // @NotBlank 는 통과시키는 값, @NotVisuallyBlank 가 막음
        mockMvc.perform(get("/books/search").param("keyword", "\u3000\u3000"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 검색어가_100자를_넘으면_400() throws Exception {
        mockMvc.perform(get("/books/search").param("keyword", "a".repeat(101)))
                .andExpect(status().isBadRequest());
    }
}
