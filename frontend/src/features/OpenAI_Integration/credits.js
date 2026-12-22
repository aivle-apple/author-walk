// AI 기능별 사용 크레딧 (서버 CreditService 의 *_COST 와 같은 값으로 맞춤)
// 실제 차감은 서버가 하며, 여기 값은 버튼의 CreditCost 배지에 보여 주는 용도입니다.

export const CREDIT_COSTS = {
  summary: 1,       // 장르·소개·요약 생성
  cover: 10,        // 장르·요약으로 표지 생성
  coverContent: 10, // 본문으로 바로 표지 생성
};
