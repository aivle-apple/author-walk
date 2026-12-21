#!/bin/bash
# BeforeInstall: 이전 버전 파일을 정리합니다. data/(DB·표지 이미지)는 지우지 않습니다.
set -e
mkdir -p /opt/bookapp/app /opt/bookapp/data/covers /opt/bookapp/logs
rm -rf /opt/bookapp/app/* /opt/bookapp/deploy /usr/share/nginx/html/bookapp
mkdir -p /usr/share/nginx/html/bookapp
echo "[before_install] done"
