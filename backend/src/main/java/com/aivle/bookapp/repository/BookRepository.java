package com.aivle.bookapp.repository;

import com.aivle.bookapp.domain.Book;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface BookRepository extends JpaRepository<Book, Long> {

    List<Book> findByTitle(String title);
    List<Book> findByTitleContaining(String keyword);
    List<Book> findByTitleAndAuthor(String title, String author);
    List<Book> findByAuthor(String author);

    List<Book> findByOwner_UserId(String userId);

    // 제목 + 본문 검색 (대소문자 무시). pattern 은 서비스에서 %, _ 를 이스케이프해 만든 '%키워드%'
    @Query("select b from Book b "
            + "where lower(b.title) like :pattern escape '\\' "
            + "or lower(cast(b.content as String)) like :pattern escape '\\'")
    List<Book> searchByTitleOrContent(@Param("pattern") String pattern);

}
