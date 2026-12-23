// json-server 와 대화하는 모듈 입니다.
/** @import { BookView, BookSummaryView, NewBookInput, BookChanges, BookQuery } from '../types.js' */
//
// 쓰기 (등록, 수정, 표지, 삭제) 는 로그인 토큰으로 누구인지 알립니다 (Authorization: Bearer)
// 화면이 아직 넘기는 아이디, 비밀번호 (credentials) 는 받지 않고 서버에도 보내지 않습니다
// -> 등록, 수정 폼에서 아이디, 비밀번호 칸을 빼도 아무 일도 일어나지 않음

import { createRequest, request as apiRequest } from '#src/api/client.js';
import { isImageDataUrl } from '#src/utils/validation/image.js';
import { queryBooks, toBookQuery } from '../utils/bookQuery.js';

// 서버의 이미지 생성 대기 시간과 응답 본문 전송 시간을 포함합니다.
const COVER_GENERATION_TIMEOUT_MS = 150_000;

// 조회 요청에서 기존 오류 형식을 유지합니다.
const request = createRequest({
  401: () => new Error('로그인이 필요합니다.', { cause: 'NOT_OWNER' }),
  403: () => new Error('이 작품을 수정, 삭제할 권한이 없습니다.', { cause: 'NOT_OWNER' }),
  404: () => new Error('요청 실패 (404)', { cause: 404 }),
});


/**
 * 도서 목록 : 전체를 받아 화면에 보이는 필드로만 검색, 정렬, 기간, 개수 조건을 적용합니다
 * @param {string | BookQuery} [query]  목록 검색 조건(검색어(q), 검색 대상(field), 정렬(sort), 기간(days), 최대 개수(limit)) 혹은 "문자열"
 * @param {string | null} [token]
 * @returns {Promise<BookSummaryView[]>}  본문(content) 없는 요약 목록
 */
export async function getBooks(query = {}, token = null) {

  // GET /books : 전체 목록 (?q= 는 작품과 크게 관련 없는 숨은 필드(e.g. passwordHash 등)까지 검색해서 쓰지 않음)
  // (passwordHash 는 서버가 응답에서 빼고 보냄)
  /** @type {BookSummaryView[]} */
  const books = await request('/books', { token });

  // 문자열이나 객체 형태의 query를 BookQuery 객체로 변환
  const bookQuery = toBookQuery(query);

  // BookQuery로 검색된 새로운 책 목록 반환
  return queryBooks(books, bookQuery);
}

/**
 * 제목·내용 검색 (GET /books/search) : 목록 응답에는 본문이 없으므로 본문 검색은 서버가 합니다
 * 검색어가 비었거나 100자를 넘으면 서버가 400 과 message 를 보냄 (부르는 쪽에서 빈 검색어는 보내지 않음)
 * @param {string} keyword
 * @param {string | null} [token]  있으면 liked 가 회원 기준으로 채워짐
 * @returns {Promise<BookSummaryView[]>}
 */
export async function searchBooks(keyword, token = null) {
  const path = `/books/search?keyword=${encodeURIComponent(keyword)}`;
  const books = await apiRequest(path, { token, expectedStatus: 200 });
  if (!Array.isArray(books)) throw new Error('검색 결과 응답을 읽을 수 없습니다.');
  return books;
}

/** @param {string} token @returns {Promise<BookSummaryView[]>} */
export async function getMyBooks(token) {
  const books = await apiRequest('/books/mine', { token, expectedStatus: 200 });
  if (!Array.isArray(books)) throw new Error('내 작품 목록 응답을 읽을 수 없습니다.');
  return books;
}


/**
 * 도서 한 권
 * @param {number | string} id
 * @param {string | null} [token]
 * @returns {Promise<BookView>}
 */
export async function getBook(id, token = null) {
  if (!/^\d+$/.test(String(id))) {
    throw new Error('잘못된 작품 번호예요.', { cause: { status: 400 } });
  }

  return request(`/books/${id}`, { token });
}

/**
 * @param {number} id
 * @param {string} token
 * @returns {Promise<{liked: boolean, likes: number}>}
 */
export async function toggleBookLike(id, token) {
  const result = await apiRequest(`/books/${id}/likes`, {
    method: 'POST',
    token,
    expectedStatus: 200,
  });
  if (typeof result?.liked !== 'boolean' || !Number.isSafeInteger(result.likes) || result.likes < 0) {
    throw new Error('서버가 올바른 좋아요 상태를 반환하지 않았어요');
  }
  return result;
}

/**
 * 등록 시 작품 소유자와 생성·수정 시각은 서버가 결정합니다.
 * @param {NewBookInput} input
 * @param {string | null} token  로그인 토큰 (useAuth 의 token)
 * @returns {Promise<BookView>}
 */
export async function createBook({ title, author, description = '', content }, token) {
  const saved = await apiRequest('/books', {
    method: 'POST',
    token,
    expectedStatus: 201,
    body: { title, author, description, content },
  });

  if (!Number.isSafeInteger(saved?.id) || saved.id <= 0) {
    throw new Error('등록 응답에서 작품 번호를 확인하지 못했습니다.');
  }

  return saved;
}

/**
 * 바뀐 필드만 보내고 서버가 관리하는 수정 시각을 응답으로 받습니다.
 * @param {number} id
 * @param {BookChanges} changes
 * @param {string | null} token  로그인 토큰
 * @returns {Promise<BookView>}
 */
export async function updateBook(id, changes, token) {
  return apiRequest(`/books/${id}`, {
    method: 'PATCH',
    token,
    expectedStatus: 200,
    body: changes,
  });
}

/**
 * 작품 정보로 표지 미리보기를 생성합니다.
 * @param {{ title: string, author: string, content?: string, genre?: string, summary?: string }} input
 * @param {string} token 로그인 토큰
 * @returns {Promise<string>}
 */
export async function generateBookCover({ title, author, content, genre = '', summary = '' }, token) {
  // 본문이 있으면 본문 바로 생성 (요약 단계 없이 한 번에), 없으면 장르·요약 기반 생성
  const usesContent = content !== undefined;
  const path = usesContent ? '/books/cover/generate-from-content' : '/books/cover/generate';
  const coverInput = usesContent
    ? { content: content.trim() }
    : { genre: genre.trim(), summary: summary.trim() };
  const result = await apiRequest(path, {
    method: 'POST',
    token,
    expectedStatus: 200,
    timeoutMs: COVER_GENERATION_TIMEOUT_MS,
    body: {
      title: title.trim(),
      author: author.trim(),
      ...coverInput,
    },
  });

  if (!isImageDataUrl(result?.coverImageDataUrl)) {
    throw new Error('서버에서 올바른 표지 이미지를 받지 못했어요.');
  }
  return result.coverImageDataUrl;
}

/**
 * AI가 만든 표지를 저장하거나 null로 제거합니다.
 * @param {number} id
 * @param {string | null} coverImageUrl
 * @param {string | null} token  로그인 토큰
 * @returns {Promise<BookView>}
 */
export async function saveCover(id, coverImageUrl, token) {
  if (coverImageUrl !== null && !isImageDataUrl(coverImageUrl)) {
    throw new Error('표지 이미지 형식이 올바르지 않습니다', { cause: 'INVALID_IMAGE' });
  }
  return updateBook(id, { coverImageUrl }, token);
}

/**
 * 소유자 또는 관리자의 작품 삭제가 성공하면 서버가 204를 반환합니다.
 * @param {number} id
 * @param {string | null} token  로그인 토큰
 * @returns {Promise<void>}
 */
export async function deleteBook(id, token) {
  await apiRequest(`/books/${id}`, { method: 'DELETE', token, expectedStatus: 204 });
}
