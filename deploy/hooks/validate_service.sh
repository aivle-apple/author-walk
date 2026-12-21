#!/bin/bash
# ValidateService: Nginx를 거쳐 백엔드가 정상 응답하는지 확인합니다.
# 실패하면 배포가 실패하고, 배포 그룹의 자동 롤백이 이전 버전으로 되돌립니다.
#  1순위: /api/actuator/health → Spring Boot /actuator/health (status UP)
#  2순위: /api/books           → Spring Boot /books (로그인 없이 200)
for i in $(seq 1 60); do
  body=$(curl -s --max-time 3 http://localhost/api/actuator/health || true)
  if echo "$body" | grep -q '"status":"UP"'; then
    echo "[validate] actuator health UP (${i} tries)"
    exit 0
  fi
  code=$(curl -s -o /dev/null --max-time 3 -w '%{http_code}' http://localhost/api/books || true)
  if [ "$code" = "200" ]; then
    echo "[validate] /api/books 200 (${i} tries)"
    exit 0
  fi
  sleep 2
done
echo "[validate] FAILED (books status: ${code})"
journalctl -u bookapp -n 50 --no-pager || true
tail -n 50 /opt/bookapp/logs/app.log || true
exit 1
