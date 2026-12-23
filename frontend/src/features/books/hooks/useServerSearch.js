// 제목·내용 검색 훅 : 서버 (GET /books/search) 에서 맞는 작품 ID 를 받아 목록을 거릅니다
//
// 목록 응답에는 본문 (content) 이 없어서 브라우저에서는 본문을 검색할 수 없습니다.
// 그래서 검색 기준이 'titleContent' 일 때만 서버에 묻고, 받은 ID 로 이미 들고 있는 목록을 거릅니다.
// 좋아요 상태, 정렬, 기간은 기존 목록과 queryBooks 를 그대로 씁니다 (검색 결과 응답은 ID 만 사용).

import { useEffect, useState } from 'react';
import { isBlank } from '#src/utils/validation/text.js';
import { searchBooks } from '../api/booksApi.js';

/** @import { BookQuery } from '../types.js' */

// 서버에서 검색하는 기준
export const SERVER_SEARCH_FIELD = 'titleContent';

/**
 * @typedef {object} ServerSearchState
 * @property {boolean} active             서버 검색 중인 기준인지 (기준이 titleContent 이고 검색어가 있음)
 * @property {Set<number> | null} ids     맞는 작품 ID (응답 전이면 null)
 * @property {boolean} loading            응답을 기다리는 중
 * @property {Error | null} error         검색 실패 (400 이면 서버 message 가 들어 있음)
 */

/**
 * 검색 기준이 titleContent 이면 서버에 검색해 맞는 작품 ID 를 돌려줍니다
 * @param {Pick<BookQuery, 'q' | 'field'>} search
 * @returns {ServerSearchState}
 */
export function useServerSearch({ q = '', field }) {
  // 서버에 보낼 검색어 (서버 검색이 아니면 null)
  const keyword = field === SERVER_SEARCH_FIELD && !isBlank(q) ? q.trim() : null;

  // 마지막으로 받은 응답과 그 검색어 (검색어가 바뀌면 응답 전까지 loading)
  const [result, setResult] = useState(
    /** @type {{ keyword: string | null, ids: Set<number> | null, error: Error | null }} */
    ({ keyword: null, ids: null, error: null }),
  );

  useEffect(() => {
    if (keyword === null) return;

    // 응답이 오기 전에 검색어가 바뀌면 이전 응답은 버림 (늦게 온 응답이 덮어쓰지 않게)
    let current = true;

    searchBooks(keyword)
      .then((books) => {
        if (current) setResult({ keyword, ids: new Set(books.map((book) => book.id)), error: null });
      })
      .catch((error) => {
        if (current) setResult({ keyword, ids: null, error });
      });

    return () => { current = false; };
  }, [keyword]);

  if (keyword === null) return { active: false, ids: null, loading: false, error: null };

  const done = result.keyword === keyword;
  return {
    active: true,
    ids: done ? result.ids : null,
    loading: !done,
    error: done ? result.error : null,
  };
}

/**
 * 서버 검색 결과로 목록을 거르고, queryBooks 에 넘길 조건에서는 검색어를 비웁니다
 * (검색은 서버가 이미 했으므로 남은 정렬, 기간만 queryBooks 가 적용)
 * @template {{ id: number }} T
 * @template {Pick<BookQuery, 'q' | 'field'>} Q
 * @param {T[]} books
 * @param {Q} search
 * @param {ServerSearchState} serverSearch
 * @returns {{ books: T[], search: Q }}
 */
export function applyServerSearch(books, search, serverSearch) {
  if (!serverSearch.active) return { books, search };

  const ids = serverSearch.ids ?? new Set();
  return {
    books: books.filter((book) => ids.has(book.id)),
    search: { ...search, q: '' },
  };
}
