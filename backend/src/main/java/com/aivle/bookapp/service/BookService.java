package com.aivle.bookapp.service;

import com.aivle.bookapp.domain.User;
import com.aivle.bookapp.dto.BookResponse;
import com.aivle.bookapp.dto.BookSummaryResponse;
import com.aivle.bookapp.dto.BookUpdateRequest;
import com.aivle.bookapp.exception.BookAccessDeniedException;
import com.aivle.bookapp.exception.BookNotFoundException;
import com.aivle.bookapp.repository.BookRepository;
import com.aivle.bookapp.utils.image.CoverUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aivle.bookapp.domain.Book;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BookService {
    private final BookRepository bookRepository;
    private final UserService userService;
    private final BookLikeService bookLikeService;
    private final CoverUtil coverUtil;

    // BOOK-01. 전체 작품 조회 (GET /books)
    public List<Book> findAll() {
        return bookRepository.findAll();
    }

    // BOOK-01. 전체 작품 조회 응답 DTO 반환
    public List<BookSummaryResponse> findAllResponse(String userId) {
        return toSummaryResponses(findAll(), userId);
    }

    // 작품 제목 & 본문 검색 (GET /books/search?keyword=...)
    public List<BookSummaryResponse> searchResponse(String keyword, String userId) {

        return toSummaryResponses(
                bookRepository.searchByTitleOrContent(toLikePattern(keyword.strip())),
                userId
        );
    }

    // BOOK-02. 작품 상세 조회 (GET /books/{id})
    public Book findById(Long id) {
        return bookRepository.findById(id)
                .orElseThrow(() -> new BookNotFoundException(id));
    }

    // BOOK-02. 작품 상세 조회 응답 DTO 반환
    public BookResponse findByIdResponse(Long id, String userId) {
        Book book = findById(id);

        return toResponse(book, userId);
    }

    // BOOK-03. 작품 등록 (POST /books)
    @Transactional
    public Book create(Book book, String userId) {
        User user = userService.findByUserId(userId);

        book.setId(null);
        book.setOwner(user);

        String coverImageUrl = book.getCoverImageUrl();

        if (coverImageUrl == null || coverImageUrl.isEmpty()) {
            book.setCoverImageUrl(null);
            book.setCoverThumbnailUrl(null);
        } else {
            CoverUtil.CoverPaths paths = coverUtil.saveCover(coverImageUrl);

            // DB 저장 실패 시 신규 표지 파일 삭제
            deleteCoverOnRollback(paths.coverImageUrl());

            book.setCoverImageUrl(paths.coverImageUrl());
            book.setCoverThumbnailUrl(paths.coverThumbnailUrl());
        }

        return bookRepository.save(book);
    }

    // BOOK-03. 작품 등록 응답 DTO 반환
    @Transactional
    public BookResponse createResponse(Book book, String userId) {
        Book saved = create(book, userId);

        return toResponse(saved, userId);
    }

    // BOOK-04. 작품 부분 수정 및 AI 표지 저장 (PATCH /books/{id})
    @Transactional
    public Book update(Long id, BookUpdateRequest request, String userId) {

        Book existing = findById(id);
        User user = userService.findByUserId(userId);

        // 소유자 및 관리자 권한 검증
        validateOwnerOrAdmin(existing, user);

        // 전달된 필드만 수정
        if (request.isTitleProvided()) {
            existing.setTitle(request.getTitle());
        }

        if (request.isAuthorProvided()) {
            existing.setAuthor(request.getAuthor());
        }

        if (request.isDescriptionProvided()) {
            existing.setDescription(request.getDescription());
        }

        if (request.isContentProvided()) {
            existing.setContent(request.getContent());
        }

        if (request.isCoverImageUrlProvided()) {
            updateCover(existing, request.getCoverImageUrl());
        }

        return bookRepository.save(existing);
    }

    // BOOK-04. 작품 수정 응답 DTO 반환
    @Transactional
    public BookResponse updateResponse(
            Long id, BookUpdateRequest request, String userId) {

        Book updated = update(id, request, userId);

        bookRepository.flush();

        return toResponse(updated, userId);
    }

    // BOOK-05. 작품 삭제 (DELETE /books/{id})
    @Transactional
    public void delete(Long id, String userId) {
        Book existing = findById(id);
        User user = userService.findByUserId(userId);

        validateOwnerOrAdmin(existing, user);

        // 기존 표지 경로 저장
        String coverImageUrl = existing.getCoverImageUrl();

        bookRepository.delete(existing);

        // DB 커밋 성공 후 표지 파일 삭제
        deleteCoverAfterCommit(coverImageUrl);
    }

    // BOOK-06. 내 작품 전체 조회 (GET /books/mine)
    public List<Book> findMine(String userId) {
        return bookRepository.findByOwner_UserId(userId);
    }

    // BOOK-06. 내 작품 전체 조회 응답 DTO 반환
    public List<BookSummaryResponse> findMineResponse(String userId) {
        return toSummaryResponses(findMine(userId), userId);
    }

    // 공통 비즈니스 로직 - 소유자 및 관리자 권한 검증
    private void validateOwnerOrAdmin(Book book, User user) {
        boolean isOwner = book.getUserId().equals(user.getUserId());
        boolean isAdmin = user.getRole() == User.Role.ADMIN;

        if (!isOwner && !isAdmin) {
            throw new BookAccessDeniedException();
        }
    }

    // 공통 비즈니스 로직 - 작품 응답 DTO 변환
    private BookResponse toResponse(Book book, String userId) {

        long likes = bookLikeService.countLikes(book.getId());

        // 비로그인 사용자는 liked를 false로 반환
        boolean liked = userId != null
                && bookLikeService.isLiked(book.getId(), userId);

        return new BookResponse(book, likes, liked);
    }

    // 공통 비즈니스 로직 - 작품 목록 응답 DTO 일괄 변환 (본문 제외 요약)
    private List<BookSummaryResponse> toSummaryResponses(List<Book> books, String userId) {

        // 작품 ID 추출
        List<Long> bookIds = books.stream()
                .map(Book::getId)
                .toList();

        // 좋아요 개수 일괄 조회
        Map<Long, Long> likeCounts =
                bookLikeService.countLikesByBookIds(bookIds);

        // 회원이 좋아요를 누른 작품 ID 일괄 조회
        Set<Long> likedBookIds =
                bookLikeService.findLikedBookIds(userId, bookIds);

        // 작품 응답 DTO 변환
        return books.stream()
                .map(book -> new BookSummaryResponse(
                        book,
                        likeCounts.getOrDefault(book.getId(), 0L),
                        likedBookIds.contains(book.getId())
                ))
                .toList();
    }

    // 공통 비즈니스 로직 - 트랜잭션 롤백 시 신규 표지 삭제
    private void deleteCoverOnRollback(String coverImageUrl) {

        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCompletion(int status) {
                        if (status == STATUS_ROLLED_BACK) {
                            coverUtil.deleteCover(coverImageUrl);
                        }
                    }
                }
        );
    }

    // 공통 비즈니스 로직 - 표지 이미지 수정 및 제거
    private void updateCover(Book book, String coverImageUrl) {

        String oldCoverImageUrl = book.getCoverImageUrl();

        // 표지 제거
        if (coverImageUrl == null || coverImageUrl.isEmpty()) {
            book.setCoverImageUrl(null);
            book.setCoverThumbnailUrl(null);

            deleteCoverAfterCommit(oldCoverImageUrl);
            return;
        }

        // 기존 표지와 동일한 경로라면 유지
        if (coverImageUrl.equals(oldCoverImageUrl)) {
            return;
        }

        // 신규 표지 저장
        CoverUtil.CoverPaths paths = coverUtil.saveCover(coverImageUrl);

        // 롤백 시 신규 표지 삭제
        deleteCoverOnRollback(paths.coverImageUrl());

        // 신규 표지 경로 반영
        book.setCoverImageUrl(paths.coverImageUrl());
        book.setCoverThumbnailUrl(paths.coverThumbnailUrl());

        // 커밋 성공 시 기존 표지 삭제
        deleteCoverAfterCommit(oldCoverImageUrl);
    }

    // 공통 비즈니스 로직 - DB 커밋 성공 후 기존 표지 삭제
    private void deleteCoverAfterCommit(String coverImageUrl) {

        if (coverImageUrl == null || coverImageUrl.isBlank()) {
            return;
        }

        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCompletion(int status) {
                        if (status == STATUS_COMMITTED) {
                            coverUtil.deleteCover(coverImageUrl);
                        }
                    }
                }
        );
    }

    /**
     * 검색어를 LIKE 패턴으로 변환합니다.
     * <p> 검색어를 소문자로 변환하고, 특수문자(\, %, _)를 이스케이프 처리한 후, 앞뒤에 %를 붙여 LIKE 패턴을 생성합니다.</p>
     * <p> 예: "Hello_World" -> "%hello\_world%" </p>
     * <p> 또한 대소문자 구분 없이 검색할 수 있습니다.</p>
     * @param keyword 검색어
     * @return LIKE 패턴 문자열
     */
    private static String toLikePattern(String keyword) {
        String escaped = keyword.toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")   // \ 를 가장 먼저 (뒤에서 넣는 \ 까지 다시 바뀌지 않게)
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
