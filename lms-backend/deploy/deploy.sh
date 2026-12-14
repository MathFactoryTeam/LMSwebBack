#!/usr/bin/env bash
# 내 PC(Git Bash)에서 실행: 지금 작업 폴더의 소스를 서버로 보내고, 서버에서 이미지를 빌드해 다시 띄운다.
#
# 사용법 (lms-backend 폴더에서):
#   bash deploy/deploy.sh <서버 공인 IP>
#   예) bash deploy/deploy.sh 140.245.1.2
#
# - 커밋하지 않은 변경도 포함된다. .gitignore 에 걸린 파일(.env, secrets/, wallet/ 등)은 보내지 않는다.
# - 서버의 /opt/lms/.env 와 /opt/lms/wallet/ 은 건드리지 않는다 (처음 한 번 push-secrets.sh 로 올린다).
# - SSH 키는 기본으로 ~/.ssh/oci_lms 를 쓴다. 바꾸려면 SSH_KEY=경로 를 앞에 붙인다.
set -euo pipefail

IP="${1:?서버 공인 IP를 주세요. 예) bash deploy/deploy.sh 140.245.1.2}"
KEY="${SSH_KEY:-$HOME/.ssh/oci_lms}"
SSH_OPTS=(-i "$KEY" -o StrictHostKeyChecking=accept-new)
TARGET="ubuntu@$IP"

cd "$(dirname "$0")/.."

echo "== 1/4 소스 묶기"
WORK_DIR="$(mktemp -d)"
ARCHIVE="$WORK_DIR/lms-src.tar.gz"
trap 'rm -rf "$WORK_DIR"' EXIT
# 추적 중인 파일 + 아직 추가 안 한 새 파일 (무시 목록 제외). 지운 파일은 빼고 묶는다.
git ls-files -z --cached --others --exclude-standard . \
  | while IFS= read -r -d '' f; do [[ -e "$f" ]] && printf '%s\0' "$f"; done \
  | tar -czf "$ARCHIVE" --null -T -
echo "   $(du -h "$ARCHIVE" | cut -f1)"

echo "== 2/4 서버로 보내기"
scp "${SSH_OPTS[@]}" -q "$ARCHIVE" "$TARGET:/tmp/lms-src.tar.gz"

echo "== 3/4 서버에서 빌드하고 다시 띄우기 (처음엔 몇 분 걸린다)"
ssh "${SSH_OPTS[@]}" "$TARGET" 'bash -s' <<'REMOTE'
set -euo pipefail
test -f /opt/lms/.env || { echo "/opt/lms/.env 가 없습니다. push-secrets.sh 를 먼저 실행하세요." >&2; exit 1; }
rm -rf /opt/lms/src && mkdir -p /opt/lms/src
tar -xzf /tmp/lms-src.tar.gz -C /opt/lms/src && rm -f /tmp/lms-src.tar.gz
cd /opt/lms/src
sudo docker build -t lms-backend:latest .
sudo docker rm -f lms >/dev/null 2>&1 || true
sudo docker run -d --name lms --restart unless-stopped \
  --env-file /opt/lms/.env \
  -v /opt/lms/wallet:/app/wallet:ro \
  -p 127.0.0.1:8080:8080 \
  lms-backend:latest >/dev/null
sudo docker image prune -f >/dev/null
REMOTE

echo "== 4/4 상태 확인 (최대 2분)"
for i in $(seq 1 24); do
  if ssh "${SSH_OPTS[@]}" "$TARGET" 'curl -fsS http://127.0.0.1:8080/actuator/health' 2>/dev/null | grep -q '"UP"'; then
    echo "   정상 기동 (UP)"
    exit 0
  fi
  sleep 5
done
echo "   2분 안에 UP 이 안 됐습니다. 로그:" >&2
ssh "${SSH_OPTS[@]}" "$TARGET" 'sudo docker logs --tail 80 lms' >&2
exit 1
