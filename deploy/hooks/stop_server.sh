#!/bin/bash
# ApplicationStop: 실행 중인 백엔드를 graceful 하게 중지합니다.
# 첫 배포라 서비스가 아직 없으면 그냥 넘어갑니다.
set -e
if systemctl list-unit-files | grep -q '^bookapp.service'; then
  systemctl stop bookapp || true
fi
echo "[stop] done"
