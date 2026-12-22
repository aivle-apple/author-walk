import { useEffect, useRef, useState } from 'react';
import { summarizeBook } from '../api/openaiBookAnalysisApi.js';

/**
 * @param {{ book: { title: string, content: string }, token: string | null,
 * onSessionExpired: (token: string) => boolean,
 * onCreditsChange?: () => void }} options
 *   onCreditsChange : 분석 요청이 끝나면 (성공은 차감, 실패는 환불) 잔액을 다시 읽도록 부모에게 알림
 */
export function useBookAnalysis({ book, token, onSessionExpired, onCreditsChange }) {
  const [genre, setGenre] = useState('');
  const [introduction, setIntroduction] = useState('');
  const [summary, setSummary] = useState('');
  const [warnings, setWarnings] = useState([]);
  const [analyzing, setAnalyzing] = useState(false);
  const [error, setError] = useState(/** @type {string | null} */ (null));
  const [message, setMessage] = useState(/** @type {string | null} */ (null));
  const busyRef = useRef(false);
  const mountedRef = useRef(false);
  const canAnalyze = !analyzing && Boolean(token && book.title.trim() && book.content.trim());

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const getAnalysisError = (error) => {
    const status = error?.cause?.status;
    if (status === 401) return '로그인이 만료됐어요. 다시 로그인해 주세요.';
    if (status === 405) return '현재 서버에서 작품 분석 요청을 지원하지 않아요.';
    if (status === 429) return error.message || '크레딧이 부족합니다.'; // 서버 문구 : 크레딧이 부족합니다. (필요 N)
    if (status === 502) return '작품 분석 서비스에 연결하지 못했어요. 다시 시도해 주세요.';
    if (status === 504 || error?.name === 'TimeoutError') return '작품 분석 응답이 지연됐어요. 잠시 후 다시 시도해 주세요.';
    if (error instanceof TypeError) return '서버에 연결하지 못했어요. 네트워크를 확인해 주세요.';
    return error instanceof Error ? error.message : '작품 분석에 실패했습니다.';
  };

  const analyze = async () => {
    if (!token || !canAnalyze || busyRef.current) return;
    busyRef.current = true;
    setAnalyzing(true);
    setError(null);
    setMessage(null);
    try {
      const result = await summarizeBook(book, token);
      if (mountedRef.current) {
        setGenre(result.genre);
        setIntroduction(result.introduction);
        setSummary(result.summary);
        setWarnings(result.warnings);
        setMessage('분석이 완료됐습니다. 예상 장르, 독자용 소개글과 표지용 요약을 확인·수정해 주세요.');
      }
    } catch (error) {
      if (error?.cause?.status === 401) onSessionExpired(token);
      if (mountedRef.current) setError(getAnalysisError(error));
    } finally {
      busyRef.current = false;
      if (mountedRef.current) setAnalyzing(false);
      onCreditsChange?.();
    }
  };

  return { genre, setGenre, introduction, setIntroduction, summary, setSummary, warnings,
    canAnalyze, analyzing, error, message, analyze };
}
