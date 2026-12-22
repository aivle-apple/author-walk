import {useState} from "react";
import "../styles/SearchBar.css";

// 검색 기준별 입력칸 안내 문구
const FIELD_TEXT = {
  titleAuthor: {label: "제목 또는 작가명", placeholder: "제목, 작가명을 검색하세요."},
  titleContent: {label: "제목 또는 내용", placeholder: "제목, 내용을 검색하세요."},
  userId: {label: "작가 아이디", placeholder: "작가 아이디 입력"},
};

/**
 * 작품 검색창
 * - titleAuthor, userId : 브라우저에서 목록을 거름
 * - titleContent : 서버 검색 (목록 응답에 본문이 없어서, useServerSearch 참고)
 * @param {{ onSearch: (search: { q: string, field: string }) => void, allowAuthorIdSearch?: boolean }} props
 */
function SearchBar({onSearch, allowAuthorIdSearch = true}) {
  const [keyword, setKeyword] = useState("");
  const [field, setField] = useState("titleAuthor");
  const text = FIELD_TEXT[field] ?? FIELD_TEXT.titleAuthor;

  const handleSearch = (e) => {
    e.preventDefault();
    onSearch({q: keyword.trim(), field});
  };

  return (
    <form className="search-bar" onSubmit={handleSearch}>
      <select aria-label="작품 검색 기준" value={field} onChange={(e) => setField(e.target.value)}>
        <option value="titleAuthor">제목·작가명</option>
        <option value="titleContent">제목·내용</option>
        {/* 작가 아이디 검색은 허용한 화면에서만 (내 작품 화면에서는 숨김) */}
        {allowAuthorIdSearch && <option value="userId">작가 아이디</option>}
      </select>
      <input
        type="text"
        aria-label={text.label}
        placeholder={text.placeholder}
        maxLength={100} // 서버 검색어 상한 (100자) 과 같게
        value={keyword}
        onChange={(e) => setKeyword(e.target.value)}
      />

      <button type="submit" aria-label="검색">
        <svg
          width="28"
          height="28"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          strokeWidth="2"
          strokeLinecap="round">
          <circle cx="11" cy="11" r="7" />
          <path d="m20 20-4-4" />
        </svg>
      </button>
    </form>
  );
}

export default SearchBar;
