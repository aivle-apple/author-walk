#!/bin/bash
# 가입한 계정을 관리자로 승격 (postgres 프로필, EC2 에서 Session Manager 로 실행)
# 사용법 : sudo bash /opt/bookapp/deploy/ops/promote-admin.sh <user_id>
# DB 접속 정보 : 환경변수 SPRING_DATASOURCE_* 가 있으면 사용, 없으면 /etc/bookapp.env (컨테이너에서도 그대로 사용 가능)
set -euo pipefail

USER_ID="${1:-}"

# 1. 가입 규칙 (DB CHECK 제약) 과 같은 형식만 허용 -> 따옴표, 공백, ; 등은 여기서 차단
if [[ ! "$USER_ID" =~ ^[A-Za-z0-9_]{2,15}$ ]]; then
  echo "사용자 ID 형식이 올바르지 않습니다 (영문, 숫자, _ 2~15자)" >&2
  exit 1
fi

# 2. 앱과 같은 DB 접속 정보 사용 (값은 화면에 출력하지 않음)
if [ -z "${SPRING_DATASOURCE_URL:-}" ] && [ -f /etc/bookapp.env ]; then
  set -a; source /etc/bookapp.env; set +a
fi
if [[ "${SPRING_DATASOURCE_URL:-}" != jdbc:postgresql://* ]]; then
  echo "PostgreSQL 접속 정보 (SPRING_DATASOURCE_URL) 가 없습니다. H2 (local) 에서는 사용할 수 없습니다." >&2
  exit 1
fi
command -v psql >/dev/null || { echo "psql 이 없습니다 (Amazon Linux : dnf install -y postgresql17)" >&2; exit 1; }

# jdbc:postgresql://host:port/db?옵션 -> host, port, db
DB_PART="${SPRING_DATASOURCE_URL#jdbc:postgresql://}"
DB_PART="${DB_PART%%\?*}"
HOST_PORT="${DB_PART%%/*}"
export PGHOST="${HOST_PORT%%:*}"
export PGPORT="5432"
[[ "$HOST_PORT" == *:* ]] && PGPORT="${HOST_PORT##*:}"
export PGDATABASE="${DB_PART#*/}"
export PGUSER="${SPRING_DATASOURCE_USERNAME:?SPRING_DATASOURCE_USERNAME 없음}"
export PGPASSWORD="${SPRING_DATASOURCE_PASSWORD:?SPRING_DATASOURCE_PASSWORD 없음}"

# 3. 값은 :'uid' 로 바인딩 (문장에 이어 붙이지 않음)
#    psql 은 -c 로 넘긴 문장의 변수는 치환하지 않으므로 문장은 표준 입력으로 전달
RESULT=$(psql -X -q -v ON_ERROR_STOP=1 -v uid="$USER_ID" -tA <<'SQL'
UPDATE users SET role = 'admin' WHERE user_id = :'uid' RETURNING user_id;
SQL
)

if [ -z "$RESULT" ]; then
  echo "해당 사용자가 없습니다. 먼저 화면에서 가입해 주세요: $USER_ID" >&2
  exit 1
fi
echo "관리자로 승격했습니다: $RESULT"
