package com.aivle.bookapp.controller;

import com.aivle.bookapp.auth.LoginUser;
import com.aivle.bookapp.domain.Book;
import com.aivle.bookapp.dto.BookLikeResponse;
import com.aivle.bookapp.dto.BookResponse;
import com.aivle.bookapp.dto.BookSummaryResponse;
import com.aivle.bookapp.dto.BookUpdateRequest;
import com.aivle.bookapp.service.BookLikeService;
import com.aivle.bookapp.service.BookService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;


@RestController
@RequestMapping("/books")
@RequiredArgsConstructor
public class BookController {
    private final BookService bookService;
    private final BookLikeService bookLikeService;

    // BOOK-01 목록 조회 (로그인 선택: 로그인 시 liked 반영)
    @GetMapping
    public List<BookSummaryResponse> getBooks(@LoginUser(required = false) String userId) {
        return bookService.findAllResponse(userId);
    }

    // BOOK-06 내 작품 전체 조회 (로그인 필수)
    @GetMapping("/mine")
    public List<BookSummaryResponse> getMyBooks(@LoginUser String userId) {
        return bookService.findMineResponse(userId);
    }

    // BOOK-02 상세 조회 (로그인 선택: 로그인 시 liked 반영)
    @GetMapping("/{id}")
    public BookResponse getBook(@LoginUser(required = false) String userId,
                                @PathVariable Long id) {
        return bookService.findByIdResponse(id, userId);
    }

    // BOOK-03 등록
    @PostMapping
    public ResponseEntity<BookResponse> createBook(@LoginUser String userId,
                                                   @Valid @RequestBody Book book) {

        BookResponse saved = bookService.createResponse(book, userId);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    // BOOK-04 부분 수정 + AI 표지 저장
    @PatchMapping("/{id}")
    public BookResponse updateBook(
            @LoginUser String userId,
            @PathVariable Long id,
            @Valid @RequestBody BookUpdateRequest request) {

        return bookService.updateResponse(id, request, userId);
    }

    // BOOK-05 삭제
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteBook(@LoginUser String userId,
                                           @PathVariable Long id) {

        bookService.delete(id, userId);
        return ResponseEntity.noContent().build();
    }

    // 좋아요 토글 (로그인 필수)
    @PostMapping("/{id}/likes")
    public BookLikeResponse toggleLike(@LoginUser String userId,
                                       @PathVariable Long id) {
        return bookLikeService.toggleLike(id, userId);
    }
}
