import {useAuth} from "../hooks/useAuth.js";
import {ADMIN_ROLE} from "#src/utils/roles.js";

/**
 * 보유 AI 크레딧 표시 (관리자는 차감되지 않으므로 "관리자")
 * 로그인 전이거나 서버가 잔액을 주지 않으면 아무것도 그리지 않음
 * @param {{ className?: string }} props
 */
function CreditBalance({className = ""}) {
  const {user} = useAuth();
  if (!user) return null;

  if (user.role === ADMIN_ROLE) {
    return <p className={className}>관리자</p>;
  }

  if (typeof user.credits !== "number") return null;

  return <p className={className}>보유 크레딧 {user.credits}</p>;
}

export default CreditBalance;
