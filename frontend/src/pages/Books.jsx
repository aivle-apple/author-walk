import {useState} from "react";
import {useNavigate} from "react-router-dom";

import {useBookLikes} from "../features/books/hooks/useBooks.js";
import {queryBooks} from "../features/books/utils/bookQuery.js";
import {useServerSearch, applyServerSearch} from "../features/books/hooks/useServerSearch.js";

import Header from "../components/Header.jsx";
import Footer from "../components/Footer.jsx";
import SearchBar from "../components/SearchBar.jsx";
import BookLikeButton from "../features/books/components/BookLikeButton.jsx";
import CoverImage from "../features/books/components/CoverImage.jsx";

/** @import { BookListState } from '../features/books/hooks/useBooks.js' */

import "../App.css";
import "../styles/font.css";
import "../styles/Books.css";

/**
 * 작품 목록 페이지
 * @param {{ booksState: Pick<BookListState, 'books' | 'loading' | 'error'>, title?: string, emptyMessage?: string, allowAuthorIdSearch?: boolean }} props
 */
function Books({booksState, title = "전체 작품", emptyMessage = "검색 결과가 없습니다.", allowAuthorIdSearch = true}) {
  const navigate = useNavigate();
  const {books, loading, error} = booksState;
  const likes = useBookLikes();

  const [search, setSearch] = useState({q: "", field: "titleAuthor"});
  const [sortBy, setSortBy] = useState("latest");

  // 제목·내용 검색이면 서버 결과 ID 로 먼저 거르고, 정렬은 queryBooks 로
  const serverSearch = useServerSearch(search);
  const scoped = applyServerSearch(books, search, serverSearch);
  const filteredBooks = queryBooks(scoped.books, {...scoped.search, sort: sortBy});

  return (
    <>
      <Header />

      <main className="books-page">
        <h1>{title}</h1>

        <SearchBar onSearch={setSearch} allowAuthorIdSearch={allowAuthorIdSearch} />

        <div className="books-toolbar">
          <select value={sortBy} onChange={(e) => setSortBy(e.target.value)}>
            <option value="latest">최신 등록순</option>
            <option value="title">이름순</option>
          </select>
        </div>

        {loading ? (
          <p>작품을 불러오는 중입니다.</p>
        ) : error ? (
          <p>작품을 불러오지 못했습니다: {String(error)}</p>
        ) : serverSearch.loading ? (
          <p>검색 중입니다.</p>
        ) : serverSearch.error ? (
          <p>검색하지 못했습니다: {serverSearch.error.message}</p>
        ) : filteredBooks.length === 0 ? (
          <p>{search.q ? "검색 결과가 없습니다." : emptyMessage}</p>
        ) : (
          <div className="books-grid">
            {filteredBooks.map((book) => (
              <article className="books-card" key={book.id}>
                <button
                  type="button"
                  className="new-book-card"
                  onClick={() => navigate(`/books/${book.id}`)}>
                  <div className="books-cover">
                    {/* 목록은 썸네일, 실패하면 원본, 그래도 없으면 "표지 없음" */}
                    <CoverImage
                      sources={[book.coverThumbnailUrl, book.coverImageUrl]}
                      alt={`${book.title} 표지`}
                      loading="lazy"
                      fallback={<span>표지 없음</span>}
                    />
                  </div>

                  <div className="books-info">
                    <h2>{book.title}</h2>
                    <p>{book.author}</p>

                    {book.description && (
                      <p className="books-description">{book.description}</p>
                    )}

                    <span className="books-date">
                      {book.createdAt?.slice(0, 10)}
                    </span>
                  </div>
                </button>
                <BookLikeButton book={book} likes={likes} />
              </article>
            ))}
          </div>
        )}
      </main>

      <Footer />
    </>
  );
}

export default Books;
