#!/usr/bin/env bash
# 내 PC(Git Bash)에서 실행: 방금 배포한 버전에 문제가 있을 때 직전 버전으로 되돌린다. 접속은 끊기지 않는다.
#
# 사용법 (lms-backend 폴더에서):
#   bash deploy/rollback.sh <서버 공인 IP>
#
# 한 번 더 실행하면 다시 새 버전으로 돌아간다. DB 변경은 되돌리지 않는다.
set -euo pipefail

IP="${1:?서버 공인 IP를 주세요.}"
KEY="${SSH_KEY:-$HOME/.ssh/oci_lms}"

ssh -i "$KEY" -o StrictHostKeyChecking=accept-new "ubuntu@$IP" \
  'flock -n /opt/lms/deploy.lock bash /opt/lms/src/deploy/release.sh rollback || { echo "되돌리지 못했습니다 (다른 배포가 진행 중이면 끝난 뒤 다시 실행하세요)." >&2; exit 1; }'
