package com.aivle.bookapp.dto;

import com.aivle.bookapp.domain.Book;
import lombok.Getter;

import java.time.Instant;

/**
 * BookResponse에서 content 필드만 제외
 * GET /books, GET /books/mine 의 결과에서 책 본문만 제외하는 데 사용 됨
 */
@Getter
public class BookSummaryResponse {

    private final Long id;
    private final String title;
    private final String author;
    private final String description;
    private final String userId;
    private final String coverImageUrl;
    private final String coverThumbnailUrl;
    private final Instant createdAt;
    private final Instant updatedAt;

    // 기존 API 응답 필드 유지
    private final long likes;
    private final boolean liked;

    public BookSummaryResponse(Book book, long likes, boolean liked) {
        this.id = book.getId();
        this.title = book.getTitle();
        this.author = book.getAuthor();
        this.description = book.getDescription();
        this.userId = book.getUserId();
        this.coverImageUrl = book.getCoverImageUrl();
        this.coverThumbnailUrl = book.getCoverThumbnailUrl();
        this.createdAt = book.getCreatedAt();
        this.updatedAt = book.getUpdatedAt();
        this.likes = likes;
        this.liked = liked;
    }




}
