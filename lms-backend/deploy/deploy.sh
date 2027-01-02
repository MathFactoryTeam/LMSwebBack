#!/usr/bin/env bash
# 내 PC(Git Bash)에서 실행: 지금 작업 폴더의 소스를 서버로 보내고, 서버에서 이미지를 빌드해 새 버전으로 바꾼다.
# 접속은 끊기지 않는다 (서버에서 release.sh 가 옛 버전과 새 버전을 잠깐 함께 띄워 넘긴다).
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

echo "== 1/3 소스 묶기"
WORK_DIR="$(mktemp -d)"
ARCHIVE="$WORK_DIR/lms-src.tar.gz"
trap 'rm -rf "$WORK_DIR"' EXIT
# 추적 중인 파일 + 아직 추가 안 한 새 파일 (무시 목록 제외). 지운 파일은 빼고 묶는다.
git ls-files -z --cached --others --exclude-standard . \
  | while IFS= read -r -d '' f; do [[ -e "$f" ]] && printf '%s\0' "$f"; done \
  | tar -czf "$ARCHIVE" --null -T -
echo "   $(du -h "$ARCHIVE" | cut -f1)"

echo "== 2/3 서버로 보내기"
REMOTE_ARCHIVE="/tmp/lms-src-$(date +%s)-$RANDOM.tar.gz"
scp "${SSH_OPTS[@]}" -q "$ARCHIVE" "$TARGET:$REMOTE_ARCHIVE"

echo "== 3/3 서버에서 빌드하고 접속 넘기기 (몇 분 걸린다. 그동안 지금 버전이 계속 접속을 받는다)"
ssh "${SSH_OPTS[@]}" "$TARGET" "bash -s -- $REMOTE_ARCHIVE" <<'REMOTE'
set -euo pipefail
trap 'rm -f "$1"' EXIT
# 두 사람이 동시에 배포하지 못하게 한다
exec 9>/opt/lms/deploy.lock
flock -n 9 || { echo "다른 배포가 진행 중입니다. 끝난 뒤 다시 실행하세요." >&2; exit 1; }
test -f /opt/lms/.env || { echo "/opt/lms/.env 가 없습니다. push-secrets.sh 를 먼저 실행하세요." >&2; exit 1; }
rm -rf /opt/lms/src && mkdir -p /opt/lms/src
tar -xzf "$1" -C /opt/lms/src
cd /opt/lms/src
sudo docker build -t lms-backend:latest . </dev/null
bash deploy/release.sh deploy </dev/null
REMOTE
