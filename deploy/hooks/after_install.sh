#!/bin/bash
# AfterInstall: 실행 계정·권한, systemd 서비스, Nginx 설정을 반영합니다.
set -e
id bookapp >/dev/null 2>&1 || useradd --system --home /opt/bookapp --shell /sbin/nologin bookapp
mkdir -p /opt/bookapp/data/covers /opt/bookapp/logs
chown -R bookapp:bookapp /opt/bookapp
chmod +x /opt/bookapp/deploy/hooks/*.sh

# 환경변수 파일은 User Data가 만듭니다. 없으면 H2(local) 기본값으로 생성합니다.
if [ ! -f /etc/bookapp.env ]; then
  cat > /etc/bookapp.env <<ENV
SPRING_PROFILES_ACTIVE=local
COVERS_DIR=/opt/bookapp/data/covers
ENV
fi
chmod 600 /etc/bookapp.env

cp /opt/bookapp/deploy/bookapp.service /etc/systemd/system/bookapp.service
cp /opt/bookapp/deploy/nginx-bookapp.conf /etc/nginx/conf.d/bookapp.conf
nginx -t
systemctl daemon-reload
systemctl enable bookapp nginx
echo "[after_install] done"
