#!/bin/bash
# EC2 User Data (Amazon Linux 2023) — 단일 EC2와 시작 템플릿 공통
# 설치: Java 17, Nginx, CodeDeploy Agent
# 설정: SSM Parameter Store 값이 있으면 사용, 없으면 H2(local) 프로필
set -e

# 리전은 인스턴스 메타데이터에서 자동으로 읽습니다 (서울·오하이오 등 어디서든 동작)
TOKEN=$(curl -s -X PUT http://169.254.169.254/latest/api/token -H "X-aws-ec2-metadata-token-ttl-seconds: 300")
REGION=$(curl -s -H "X-aws-ec2-metadata-token: $TOKEN" http://169.254.169.254/latest/meta-data/placement/region)

dnf update -y
dnf install -y java-17-amazon-corretto-headless nginx ruby wget

# CodeDeploy Agent
cd /tmp
wget -q "https://aws-codedeploy-${REGION}.s3.${REGION}.amazonaws.com/latest/install"
chmod +x ./install && ./install auto
systemctl enable --now codedeploy-agent

get_param() {
  aws ssm get-parameter --region "$REGION" --name "$1" --with-decryption \
    --query Parameter.Value --output text 2>/dev/null || true
}
OPENAI=$(get_param /aw5/OPENAI_API_KEY)
DB_URL=$(get_param /aw5/SPRING_DATASOURCE_URL)
DB_USER=$(get_param /aw5/SPRING_DATASOURCE_USERNAME)
DB_PASS=$(get_param /aw5/SPRING_DATASOURCE_PASSWORD)

{
  echo "COVERS_DIR=/opt/bookapp/data/covers"
  if [ -n "$DB_URL" ]; then
    echo "SPRING_PROFILES_ACTIVE=postgres"
    echo "SPRING_DATASOURCE_URL=${DB_URL}"
    echo "SPRING_DATASOURCE_USERNAME=${DB_USER}"
    echo "SPRING_DATASOURCE_PASSWORD=${DB_PASS}"
  else
    echo "SPRING_PROFILES_ACTIVE=local"
  fi
  [ -n "$OPENAI" ] && echo "OPENAI_API_KEY=${OPENAI}"
} > /etc/bookapp.env
chmod 600 /etc/bookapp.env

systemctl enable --now nginx
