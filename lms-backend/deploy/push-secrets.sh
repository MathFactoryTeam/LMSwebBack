#!/usr/bin/env bash
# 내 PC(Git Bash)에서 실행: 비밀 파일을 서버로 올린다. 처음 한 번, 그리고 값이 바뀔 때만.
#   lms-backend/.env               -> /opt/lms/.env (권한 600)
#   lms-backend/wallet/Wallet_*.zip -> /opt/lms/wallet/ 에 풀기 (권한 600)
#
# 사용법 (lms-backend 폴더에서):
#   bash deploy/push-secrets.sh <서버 공인 IP>
#
# 파일 내용은 화면에 출력하지 않는다. 바꾼 .env 를 반영하려면 deploy.sh 를 다시 실행한다.
set -euo pipefail

IP="${1:?서버 공인 IP를 주세요.}"
KEY="${SSH_KEY:-$HOME/.ssh/oci_lms}"
SSH_OPTS=(-i "$KEY" -o StrictHostKeyChecking=accept-new)
TARGET="ubuntu@$IP"

cd "$(dirname "$0")/.."

test -f .env || { echo ".env 가 없습니다. .env.example 을 복사해 채워 주세요." >&2; exit 1; }
if grep -qE '^[A-Z0-9_]+=.*change-me' .env; then
  echo ".env 에 아직 change-me 로 남은 값이 있습니다:" >&2
  grep -E '^[A-Z0-9_]+=.*change-me' .env | cut -d= -f1 >&2
  exit 1
fi

echo "== .env 올리기"
scp "${SSH_OPTS[@]}" -q .env "$TARGET:/opt/lms/.env.new"
ssh "${SSH_OPTS[@]}" "$TARGET" 'chmod 600 /opt/lms/.env.new && mv /opt/lms/.env.new /opt/lms/.env'

WALLET_ZIP=$(ls wallet/Wallet_*.zip 2>/dev/null | head -n 1 || true)
if [[ -n "$WALLET_ZIP" ]]; then
  echo "== DB 지갑 올리기 ($(basename "$WALLET_ZIP"))"
  scp "${SSH_OPTS[@]}" -q "$WALLET_ZIP" "$TARGET:/tmp/wallet.zip"
  # 컨테이너는 uid 1001(app)로 실행되므로 지갑을 그 사용자가 읽을 수 있게 한다
  ssh "${SSH_OPTS[@]}" "$TARGET" 'set -e
    sudo rm -rf /opt/lms/wallet/*
    sudo unzip -q -o /tmp/wallet.zip -d /opt/lms/wallet
    rm -f /tmp/wallet.zip
    sudo chown -R 1001:1001 /opt/lms/wallet
    sudo chmod 700 /opt/lms/wallet
    sudo chmod 600 /opt/lms/wallet/*'
else
  echo "== wallet/Wallet_*.zip 이 없어 지갑은 건너뜁니다"
fi

echo "완료. 반영하려면: bash deploy/deploy.sh $IP"
