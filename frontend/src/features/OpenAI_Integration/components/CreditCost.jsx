import { useAuth } from '../../auth/hooks/useAuth.js';
import { ADMIN_ROLE } from '#src/utils/roles.js';
import '../../../styles/CreditCost.css';

/**
 * AI 버튼 안에 붙이는 사용 크레딧 배지 (예: "10 크레딧")
 * 관리자 (차감 없음) 와 로그인 전에는 그리지 않음
 * @param {{ cost: number }} props
 */
export default function CreditCost({ cost }) {
  const { user } = useAuth();
  if (!user || user.role === ADMIN_ROLE) return null;

  return <span className="credit-cost">{cost} 크레딧</span>;
}
