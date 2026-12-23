import { useSummaryBookCoverGenerator } from '../hooks/useSummaryBookCoverGenerator.js';
import { CREDIT_COSTS } from '../credits.js';
import CreditCost from './CreditCost.jsx';
import '../../../styles/BookCoverGenerator.css';

/**
 * 부모는 표지 생성에 사용하는 입력이 바뀌면 key를 바꿔 이전 미리보기를 초기화합니다.
 * @param {{ title: string, author: string, content?: string, genre?: string, summary?: string, token: string | null,
 * onSessionExpired: (token: string) => boolean,
 * onCreditsChange?: () => void,
 * saveDisabled?: boolean, onSave?: (dataUrl: string) => Promise<void> }} props
 */
export default function SummaryBookCoverGenerator({ title, author, content, genre, summary, token, onSessionExpired, onCreditsChange, saveDisabled = false, onSave }) {
  const { cover, generating, saving, error, message, generate, save } =
    useSummaryBookCoverGenerator({ title, author, content, genre, summary, token, onSessionExpired, onCreditsChange, onSave });
  const busy = generating || saving;
  const hasBookInfo = Boolean(title.trim() && author.trim());
  const usesContent = content !== undefined;
  const hasCoverInputs = usesContent ? Boolean(content.trim()) : Boolean(genre?.trim() && summary?.trim());
  const generateLabel = usesContent ? '본문으로 표지 생성' : '장르·요약으로 표지 생성';
  const generateCost = usesContent ? CREDIT_COSTS.coverContent : CREDIT_COSTS.cover; // 버튼 배지에 표시
  const inputNotice = usesContent ? '작품 본문을 입력해 주세요.' : 'AI 작품 분석 영역에 장르와 표지 제작용 요약을 입력해 주세요.';
  const canGenerate = !busy && Boolean(token) && hasBookInfo && hasCoverInputs;

  return (
    <div className="book-cover-generator" aria-busy={busy}>
      <button type="button" className="cover-gen-submit" onClick={generate} disabled={!canGenerate}>
        {generating ? '표지 생성 중…' : <>{generateLabel}<CreditCost cost={generateCost} /></>}
      </button>
      {!hasCoverInputs && <p className="cover-gen-status">{inputNotice}</p>}
      {generating && <p className="cover-gen-status cover-gen-status--loading" role="status">표지를 생성하고 있습니다.</p>}
      {error && <p className="cover-gen-error" role="alert">{error}</p>}
      {message && <p className="cover-gen-status" role="status">{message}</p>}
      {cover && (
        <div className="cover-gen-result">
          <img className="generated-cover" src={cover} alt={`${title} 표지 미리보기`} />
          {onSave && <button type="button" className="cover-gen-save" onClick={save} disabled={busy || saveDisabled}>
            {saving ? '저장 중…' : '이 표지 저장'}
          </button>}
          {onSave && <p>저장하면 현재 작품 표지가 교체됩니다.</p>}
        </div>
      )}
    </div>
  );
}
