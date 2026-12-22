import {useRef, useState} from "react";
import {useNavigate, useParams} from "react-router-dom";

import Header from "../components/Header.jsx";
import Footer from "../components/Footer.jsx";
// @deprecated 본문을 OpenAI로 직접 전송하던 표지 생성기
// import BookCoverGenerator from "../features/OpenAI_Integration/components/BookCoverGenerator.jsx";
import BookAnalysis from "../features/OpenAI_Integration/components/BookAnalysis.jsx";
import SummaryBookCoverGenerator from "../features/OpenAI_Integration/components/SummaryBookCoverGenerator.jsx";
import {useBookAnalysis} from "../features/OpenAI_Integration/hooks/useBookAnalysis.js";
import {useBookDetail} from "../features/books/hooks/useBooks.js";
import CoverImage from "../features/books/components/CoverImage.jsx";
import {useAuth} from "../features/auth/hooks/useAuth.js";
import CreditBalance from "../features/auth/components/CreditBalance.jsx";

import {
  EDITABLE_FIELDS,
  normalizeBookInput,
  validateBookChanges,
} from "../features/books/utils/bookValidation.js";
import {countChars} from "#src/utils/validation/text.js";
import {canModifyBook} from "#src/utils/roles.js";

/** @import { BookListState } from '../features/books/hooks/useBooks.js' */

import "../styles/BookCreate.css";

function FieldError({name, message}) {
  if (!message) return null;
  return <p id={`${name}-error`} className="book-registration-error" role="alert">{message}</p>;
}

/**
 * 작품 수정 페이지 : 기존 값을 useBookDetail 로 불러온 뒤 수정 폼을 보여 줍니다
 * @param {{ editBook: BookListState['editBook'], changeCover: BookListState['changeCover'] }} props
 */
function BookEdit({editBook, changeCover}) {
  const {id} = useParams();
  const {user, checking} = useAuth();

  // 기존 작품 불러오기 (주소, 타임아웃, 404 문구는 booksApi 와 훅이 처리)
  const {book, loading, error, setBook} = useBookDetail(id ?? "");

  function renderNotice(message) {
    return (
      <>
        <Header />
        <main className="book-create-page">
          <p>{message}</p>
        </main>
        <Footer />
      </>
    );
  }

  if (loading || (!book && !error)) return renderNotice("작품 정보를 불러오는 중...");
  if (error || !book) return renderNotice(error || "작품을 찾을 수 없습니다.");
  if (checking) return renderNotice("로그인 정보를 확인하는 중...");
  if (!user) return renderNotice("로그인한 뒤 작품을 수정해 주세요.");
  if (!canModifyBook(user, book)) return renderNotice("이 작품을 수정할 권한이 없습니다.");

  // key : 다른 작품으로 이동하면 폼을 새로 만들어 그 작품 값으로 다시 채움
  return (
    <BookEditForm
      key={book.id}
      book={book}
      editBook={editBook}
      changeCover={changeCover}
      onBookChange={setBook}
    />
  );
}

/**
 * 수정 폼 : 불러온 작품으로 처음부터 채운 상태로 시작하고, 저장은 editBook 으로 바뀐 필드만 보냅니다
 * (Effect 로 나중에 채우지 않고 useState 초기값으로 채워, 빈 폼이 잠깐 보이거나 렌더링이 한 번 더 일어나지 않게)
 * @param {{
 *   book: import('../features/books/types.js').BookView,
 *   editBook: BookListState['editBook'],
 *   changeCover: BookListState['changeCover'],
 *   onBookChange: (book: import('../features/books/types.js').BookView) => void,
 * }} props
 */
function BookEditForm({book, editBook, changeCover, onBookChange}) {
  const navigate = useNavigate();
  const {token, clearAuth, refreshMe} = useAuth();

  const [form, setForm] = useState(() => ({
    title: book.title ?? "",
    author: book.author ?? "",
    description: book.description ?? "",
    content: book.content ?? "",
  }));

  const [saving, setSaving] = useState(/** @type {"text" | "cover" | "remove" | null} */ (null));
  const savingRef = useRef(false);
  const [fieldErrors, setFieldErrors] = useState({});
  const [textNotice, setTextNotice] = useState("");
  const [coverError, setCoverError] = useState("");
  const [coverNotice, setCoverNotice] = useState("");

  const handleChange = (e) => {
    const {name, value} = e.target;

    setForm((prev) => ({...prev, [name]: value}));
    setFieldErrors((prev) => ({...prev, [name]: undefined}));
    setTextNotice("");
  };

  const getFieldProps = (name) => ({
    id: name,
    name,
    value: form[name],
    onChange: handleChange,
    disabled: saving === "text",
    "aria-invalid": Boolean(fieldErrors[name]),
    "aria-describedby": fieldErrors[name] ? `${name}-error` : undefined,
  });

  const getSaveError = (error, fallback) => {
    const status = error?.cause?.status;
    if (status === 401) {
      clearAuth(token);
      return "로그인이 만료됐어요. 다시 로그인해 주세요.";
    }
    if (status === 403) return "이 작품을 수정할 권한이 없습니다.";
    if (status === 404) return "작품을 찾을 수 없습니다.";
    if (status === 400 || error?.cause === "INVALID_IMAGE") return error.message || fallback;
    return fallback;
  };

  const handleSaveCover = async (coverImageUrl) => {
    if (savingRef.current) throw new Error("저장이 끝난 뒤 다시 시도해 주세요.");
    savingRef.current = true;
    setSaving(coverImageUrl === null ? "remove" : "cover");
    setCoverError("");
    setCoverNotice("");

    try {
      const updated = await changeCover(book.id, coverImageUrl);
      onBookChange(updated);
    } catch (error) {
      throw new Error(getSaveError(error, "표지를 변경하지 못했어요. 다시 시도해 주세요."), {cause: error});
    } finally {
      savingRef.current = false;
      setSaving(null);
    }
  };

  const handleRemoveCover = async () => {
    if (savingRef.current || !confirm("현재 표지를 제거할까요?")) return;

    try {
      await handleSaveCover(null);
      setCoverNotice("표지를 제거했습니다.");
    } catch (error) {
      setCoverError(error.message);
    }
  };

  // 작품 수정
  const handleSubmit = async (event) => {
    event.preventDefault();
    if (savingRef.current) return;
    setTextNotice("");
    setFieldErrors({});
    const clean = normalizeBookInput(form);

    // 불러온 원본과 비교해 바뀐 필드만 고르기 (PATCH 는 바뀐 필드만 보냄)
    /** @type {import('../features/books/types.js').BookChanges} */
    const changes = {};
    for (const field of EDITABLE_FIELDS) {
      const original = book[field] ?? "";
      if (form[field] !== original && clean[field] !== original) changes[field] = clean[field];
    }

    // 바뀐 글이 없어도 수정을 마친 것으로 보고 상세로 이동 (표지만 저장한 뒤 누르는 경우 등, 서버 요청은 보내지 않음)
    if (Object.keys(changes).length === 0) {
      alert("작품이 수정되었습니다.");
      navigate(`/books/${book.id}`);
      return;
    }

    // 바뀐 필드만 검사
    const errors = validateBookChanges(changes);
    if (Object.keys(errors).length) {
      setFieldErrors(errors);
      return;
    }

    savingRef.current = true;
    setSaving("text");

    try {
      // 서버가 로그인 토큰으로 권한을 확인한 후 수정 (성공하면 App 의 목록에도 반영)
      await editBook(book.id, changes);

      alert("작품이 수정되었습니다.");
      navigate(`/books/${book.id}`);
    } catch (error) {
      const serverErrors = error?.cause?.status === 400 ? error.cause.errors : undefined;
      const knownErrors = Object.fromEntries(EDITABLE_FIELDS
        .filter((field) => typeof serverErrors?.[field] === "string" && serverErrors[field].trim())
        .map((field) => [field, serverErrors[field]]));
      if (Object.keys(knownErrors).length) {
        setFieldErrors(knownErrors);
      } else {
        setTextNotice(getSaveError(error, "작품 수정에 실패했습니다."));
      }
    } finally {
      savingRef.current = false;
      setSaving(null);
    }
  };

  const aiBook = {
    title: form.title,
    author: form.author,
    content: form.content,
  };
  const analysis = useBookAnalysis({book: aiBook, token, onSessionExpired: clearAuth, onCreditsChange: refreshMe});

  return (
    <>
      <Header />

      <main className="book-create-page">
        <div className="book-edit-layout">
          <form className="book-edit-form" onSubmit={handleSubmit}>
            <h1>작품 수정</h1>
            <div className="book-create-layout">
              <section>
                <h2>작품 정보</h2>
                <div className="book-create-info">
                  <div className="book-create-field">
                    <label htmlFor="title">작품 제목</label>
                    <input {...getFieldProps("title")} />
                    <FieldError name="title" message={fieldErrors.title} />
                  </div>

                  <div className="book-create-field">
                    <label htmlFor="author">작가명</label>
                    <input {...getFieldProps("author")} />
                    <FieldError name="author" message={fieldErrors.author} />
                  </div>

                  <div className="book-create-field book-create-description">
                    <label htmlFor="description">작품 소개</label>
                    <textarea {...getFieldProps("description")} />
                    <FieldError name="description" message={fieldErrors.description} />
                  </div>
                </div>
              </section>

              <section>
                <h2><label htmlFor="content">작품 내용</label></h2>
                <textarea className="book-create-content" {...getFieldProps("content")} />
                <FieldError name="content" message={fieldErrors.content} />
                <p className="book-create-count">글자수 {countChars(form.content)}자</p>
              </section>
            </div>

            <div className="book-edit-form-actions">
              {textNotice && <p role="status">{textNotice}</p>}
              <button type="submit" className="book-create-submit" disabled={saving !== null}>
                {saving === "text" ? "수정 중..." : "작품 수정 완료"}
              </button>
            </div>
          </form>

          <div className="book-edit-ai-tools">
            {/* AI 버튼의 비용과 바로 비교할 수 있도록 AI 영역 맨 위에 보유 크레딧 표시 (두 칸 전체 폭) */}
            <CreditBalance className="book-edit-credits" />

            <div>
              <section className="book-create-cover-preview">
                <h2>현재 적용된 표지</h2>
                {book.coverImageUrl ? (
                  <>
                    <CoverImage
                      sources={[book.coverImageUrl, book.coverThumbnailUrl]}
                      alt={`${form.title} 표지`}
                      className="book-create-cover-image"
                      fallback={<p>표지를 불러오지 못했습니다.</p>}
                    />
                    <button type="button" className="book-edit-cover-remove" onClick={handleRemoveCover} disabled={saving !== null}>
                      {saving === "remove" ? "표지 제거 중..." : "표지 제거"}
                    </button>
                  </>
                ) : <p>적용된 표지가 없습니다.</p>}
                {coverError && <p className="book-registration-error" role="alert">{coverError}</p>}
                {coverNotice && <p role="status">{coverNotice}</p>}
              </section>
              <section className="book-create-ai-section">
                <h2>본문 기반 표지 생성</h2>

                {/* @deprecated API 키를 입력해 OpenAI를 직접 호출하던 표지 생성기
                <BookCoverGenerator book={aiBook} onSave={handleSaveCover} saveDisabled={saving !== null} />
                */}
                <SummaryBookCoverGenerator
                  key={JSON.stringify([aiBook.title, aiBook.author, aiBook.content])}
                  title={aiBook.title}
                  author={aiBook.author}
                  content={aiBook.content}
                  token={token}
                  onSessionExpired={clearAuth}
                  onCreditsChange={refreshMe}
                  saveDisabled={saving !== null}
                  onSave={handleSaveCover}
                />
              </section>
            </div>

            <div>
              <section className="book-create-ai-section">
                <h2>AI 작품 분석</h2>

                <BookAnalysis book={aiBook} analysis={analysis} />
              </section>
              <section className="book-create-ai-section book-edit-summary-cover">
                <h2>장르·요약 기반 표지 생성</h2>

                <SummaryBookCoverGenerator
                  key={JSON.stringify([aiBook.title, aiBook.author, analysis.genre, analysis.summary])}
                  title={aiBook.title}
                  author={aiBook.author}
                  genre={analysis.genre}
                  summary={analysis.summary}
                  token={token}
                  onSessionExpired={clearAuth}
                  onCreditsChange={refreshMe}
                  saveDisabled={saving !== null}
                  onSave={handleSaveCover}
                />
              </section>
            </div>
          </div>
        </div>
      </main>

      <Footer />
    </>
  );
}

export default BookEdit;
