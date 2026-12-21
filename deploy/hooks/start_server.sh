#!/bin/bash
# ApplicationStart: 백엔드를 시작하고 Nginx 설정을 다시 읽습니다.
set -e
systemctl restart bookapp
systemctl reload nginx || systemctl restart nginx
echo "[start] done"
