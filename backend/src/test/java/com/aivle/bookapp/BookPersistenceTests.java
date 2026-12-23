package com.aivle.bookapp;

import com.aivle.bookapp.domain.BookLike;
import com.aivle.bookapp.domain.Book;
import jakarta.validation.ConstraintViolationException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.Hibernate;
import org.hibernate.SessionFactory;
import tools.jackson.databind.ObjectMapper;
import com.aivle.bookapp.repository.BookLikeRepository;
import com.aivle.bookapp.repository.BookRepository;
import com.aivle.bookapp.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.context.transaction.TestTransaction;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class BookPersistenceTests {
    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository users;
    @Autowired BookRepository books;
    @Autowired BookLikeRepository likes;
    @Autowired EntityManager entityManager;
    @Autowired EntityManagerFactory entityManagerFactory;
    @Autowired ObjectMapper objectMapper;

    @Test
    void bookResponsesReadOwnerIdsWithoutLoadingUsers() {
        entityManager.clear();
        var statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();
        try {
            var result = books.findAll();
            var response = objectMapper.valueToTree(result);
            assertThat(result).hasSize(2);
            for (int index = 0; index < result.size(); index++) {
                assertThat(response.get(index).get("userId").asString())
                        .isEqualTo(result.get(index).getUserId());
                assertThat(Hibernate.isInitialized(result.get(index).getOwner())).isFalse();
            }
            assertThat(statistics.getPrepareStatementCount()).isOne();
        } finally {
            statistics.setStatisticsEnabled(false);
        }
        assertThat(users.findById("admin")).isPresent();
    }

    @Test
    void invalidTextIsRejectedBeforeInsertion() {
        var book = new Book(null, "\u00a0", "글\u202e쓴이");
        book.setOwner(users.findByUserId("admin").orElseThrow());
        book.setDescription("Z\u0336\u0352\u0353");
        book.setContent("본문\u0000");
        assertThatThrownBy(() -> books.saveAndFlush(book))
                .isInstanceOfSatisfying(ConstraintViolationException.class, error ->
                        assertThat(error.getConstraintViolations())
                                .extracting(violation -> violation.getPropertyPath().toString())
                                .contains("title", "author", "description", "content"));
    }

    @Test
    void unicodeBookTextIsValidatedOnInsertAndUpdate() {
        var book = new Book(null, "😀".repeat(100), "글쓴이");
        book.setOwner(users.findByUserId("admin").orElseThrow());
        book.setContent("첫 문단\n두 번째 문단 👨‍👩‍👧");
        books.saveAndFlush(book);
        assertThat(jdbc.queryForObject("select content from books where id = ?", String.class, book.getId()))
                .isEqualTo(book.getContent());
        book.setTitle("숨은\u200B문자");
        assertThatThrownBy(books::flush).isInstanceOf(ConstraintViolationException.class);
    }

    @Test
    void tablesContainExactlyTheAgreedColumns() {
        String columns = """
                select upper(column_name) from information_schema.columns
                where table_schema = current_schema and upper(table_name) = ?
                """;
        assertThat(jdbc.queryForList(columns, String.class, "USERS")).containsExactlyInAnyOrder(
                "USER_ID", "PASSWORD_HASH", "ROLE", "CREDITS", "CREATED_AT");
        assertThat(jdbc.queryForList(columns, String.class, "BOOKS")).containsExactlyInAnyOrder(
                "ID", "TITLE", "AUTHOR", "DESCRIPTION", "CONTENT", "USER_ID",
                "COVER_IMAGE_URL", "COVER_THUMBNAIL_URL", "CREATED_AT", "UPDATED_AT");
        assertThat(jdbc.queryForList(columns, String.class, "BOOK_LIKES")).containsExactlyInAnyOrder(
                "ID", "BOOK_ID", "USER_ID");
        assertThat(jdbc.queryForList(columns, String.class, "CREDIT_LEDGER")).containsExactlyInAnyOrder(
                "ID", "USER_ID", "DELTA", "REASON", "REFUND_OF", "CREATED_AT");
    }

    @Test
    void sqlDefaultsAndRepositoriesUseTheSameSchema() {
        jdbc.update("insert into users(user_id,password_hash,created_at) values ('reader_1','test-hash',current_timestamp)");
        jdbc.update("""
                insert into books(title,author,content,user_id,created_at,updated_at)
                values ('Title','Author','Content','reader_1',current_timestamp,current_timestamp)
                """);
        assertThat(users.findByUserId("reader_1").orElseThrow().getRole().name()).isEqualTo("USER");
        assertThat(users.findByUserId("reader_1").orElseThrow().getCredits()).isEqualTo(100); // SQL 기본값
        var book = books.findByOwner_UserId("reader_1").get(0);
        assertThat(book.getDescription()).isEmpty();
        assertThat(likes.countByBook_Id(book.getId())).isZero();
        assertThatThrownBy(() -> jdbc.update("delete from users where user_id = 'reader_1'"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void likesAreCountedPerBookAndCancelledPerUser() {
        var first = books.findById(1L).orElseThrow();
        var second = books.findById(2L).orElseThrow();
        var alice = first.getOwner();
        var bob = second.getOwner();
        likes.save(new BookLike(first, alice));
        likes.save(new BookLike(first, bob));
        likes.save(new BookLike(second, alice));
        assertThat(likes.countByBook_Id(first.getId())).isEqualTo(2);

        likes.delete(likes.findByBook_IdAndUser_UserId(first.getId(), alice.getUserId()).orElseThrow());
        assertThat(likes.existsByBook_IdAndUser_UserId(first.getId(), alice.getUserId())).isFalse();
        assertThat(likes.existsByBook_IdAndUser_UserId(first.getId(), bob.getUserId())).isTrue();
        assertThat(likes.countByBook_Id(first.getId())).isOne();
        assertThat(likes.countByBook_Id(second.getId())).isOne();

        books.delete(first);
        books.flush();
        assertThat(likes.countByBook_Id(first.getId())).isZero();
        assertThat(likes.countByBook_Id(second.getId())).isOne();
    }

    @Test
    void batchCountsMatchSingleCountsAndUseOneQuery() {
        var first = books.findById(1L).orElseThrow();
        var second = books.findById(2L).orElseThrow();
        likes.save(new BookLike(first, first.getOwner()));
        likes.save(new BookLike(first, second.getOwner()));
        likes.flush();
        var statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();
        try {
            var counts = likes.countLikesByBookIds(List.of(first.getId(), second.getId()));
            assertThat(counts).hasSize(1);
            assertThat(counts.get(0).getBookId()).isEqualTo(first.getId());
            assertThat(counts.get(0).getLikeCount()).isEqualTo(2L);
            assertThat(statistics.getPrepareStatementCount()).isOne();
        } finally {
            statistics.setStatisticsEnabled(false);
        }
        assertThat(likes.countByBook_Id(first.getId())).isEqualTo(2L);
        assertThat(likes.countLikesByBookIds(List.of(second.getId(), -1L))).isEmpty();
    }

    @Test
    void deletingMemberLikesAllowsAccountDeletionAndPreservesOtherMembers() {
        var reader = users.findById("admin").orElseThrow();
        assertThat(books.findByOwner_UserId(reader.getUserId())).isEmpty();
        var first = books.findById(1L).orElseThrow();
        var second = books.findById(2L).orElseThrow();
        likes.save(new BookLike(first, reader));
        likes.save(new BookLike(second, reader));
        likes.save(new BookLike(first, first.getOwner()));
        likes.flush();

        likes.deleteByUser_UserId(reader.getUserId());
        users.delete(reader);
        users.flush();
        entityManager.clear();

        assertThat(users.findById("admin")).isEmpty();
        assertThat(likes.countByBook_Id(first.getId())).isOne();
        assertThat(likes.countByBook_Id(second.getId())).isZero();
        assertThat(books.count()).isEqualTo(2);
        likes.deleteByUser_UserId("admin");
        likes.flush();
        assertThat(likes.count()).isOne();
    }

    @Test
    void rollingBackWithdrawalRestoresAccountAndLikes() {
        var book = books.findById(1L).orElseThrow();
        var reader = users.findById("admin").orElseThrow();
        var saved = likes.saveAndFlush(new BookLike(book, reader));
        Long likeId = saved.getId();
        TestTransaction.flagForCommit();
        TestTransaction.end();
        try {
            TestTransaction.start();
            likes.deleteByUser_UserId("admin");
            users.deleteById("admin");
            users.flush();
            assertThat(users.findById("admin")).isEmpty();
            TestTransaction.flagForRollback();
            TestTransaction.end();

            TestTransaction.start();
            entityManager.clear();
            assertThat(users.findById("admin")).isPresent();
            assertThat(likes.findById(likeId)).isPresent();
        } finally {
            if (TestTransaction.isActive()) {
                TestTransaction.flagForRollback();
                TestTransaction.end();
            }
            TestTransaction.start();
            likes.deleteById(likeId);
            TestTransaction.flagForCommit();
            TestTransaction.end();
        }
    }

    @Test
    void duplicateLikeIsRejectedByTheDatabase() {
        var book = books.findById(1L).orElseThrow();
        var user = book.getOwner();
        likes.saveAndFlush(new BookLike(book, user));
        assertThatThrownBy(() -> likes.saveAndFlush(new BookLike(book, user)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
