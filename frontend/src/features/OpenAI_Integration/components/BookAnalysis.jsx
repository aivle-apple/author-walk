import { BOOK_ANALYSIS_LIMITS } from '../api/openaiBookAnalysisApi.js';
import { CREDIT_COSTS } from '../credits.js';
import CreditCost from './CreditCost.jsx';
import '../../../styles/BookAnalysis.css';

/**
 * @param {{ book: { content: string },
 * analysis: ReturnType<typeof import('../hooks/useBookAnalysis.js').useBookAnalysis> }} props
 */
export default function BookAnalysis({ book, analysis }) {
  const { genre, setGenre, introduction, setIntroduction, summary, setSummary, warnings,
    canAnalyze, analyzing, error, message, analyze } = analysis;
  const busy = analyzing;

  return (
    <section className="book-analysis" aria-busy={busy}>
      <form onSubmit={(e) => { e.preventDefault(); analyze(); }}>
        <button type="submit" disabled={!canAnalyze}>
          {analyzing ? '작품 분석 중…' : <>장르·소개·요약 생성<CreditCost cost={CREDIT_COSTS.summary} /></>}
        </button>
      </form>
      {!book.content?.trim() && <p>분석할 작품 내용이 없습니다.</p>}
      {analyzing && <p role="status">작품 전문을 읽고 있습니다. 잠시 기다려 주세요.</p>}
      {error && <p role="alert">{error}</p>}
      {message && <p role="status">{message}</p>}
      {warnings.length > 0 && (
        <div role="status">
          <h4>분석 시 확인할 사항</h4>
          <p>원문에 분석 지시로 의심되는 내용이 있습니다. AI의 참고 판단이며 작품 차단 사유는 아닙니다.</p>
          {/* AI 결과는 HTML이나 명령으로 실행하지 않고 React 텍스트로만 표시합니다. */}
          <ul>{warnings.map((warning, index) => <li key={index}>{warning}</li>)}</ul>
        </div>
      )}
      <div className="book-analysis-result">
        <p>분석 결과를 확인하고 필요한 부분을 수정할 수 있습니다.</p>
        <label>
          예상 장르
          <input value={genre} onChange={(e) => setGenre(e.target.value)} disabled={busy}
            maxLength={BOOK_ANALYSIS_LIMITS.genre}
            placeholder="예: 현대소설, 사회소설" />
        </label>
        <label>
          독자용 소개글
          <textarea value={introduction} onChange={(e) => setIntroduction(e.target.value)} disabled={busy}
            maxLength={BOOK_ANALYSIS_LIMITS.introduction}
            rows={4} placeholder="결말을 공개하지 않고 인물과 중심 갈등을 소개합니다." />
        </label>
        <label>
          표지 제작용 요약
          <textarea value={summary} onChange={(e) => setSummary(e.target.value)} disabled={busy}
            maxLength={BOOK_ANALYSIS_LIMITS.summary}
            rows={7} placeholder="표지 구상에 필요한 배경·인물 관계·분위기·시각적 소재를 정리합니다." />
        </label>
        {(genre.trim() || introduction.trim() || summary.trim()) && (
          <details>
            <summary>분석 결과 JSON 확인</summary>
            <pre>{JSON.stringify({ genre: genre.trim(), introduction: introduction.trim(), summary: summary.trim(), warnings }, null, 2)}</pre>
          </details>
        )}
      </div>
    </section>
  );
}
