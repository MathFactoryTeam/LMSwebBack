#!/usr/bin/env bash
# 서버에서 실행된다 (deploy.sh 와 rollback.sh 가 부른다). 접속을 끊지 않고 새 버전으로 넘긴다.
#
#   자리 두 개: lms-blue(8080), lms-green(8081). Nginx 는 GREEN_FLAG 파일이 있으면 green, 없으면 blue 로 보낸다.
#   1) 비어 있는 자리에 새 버전을 띄우고, 정상(UP)이 될 때까지 기다린다. 그동안 손님은 지금 버전을 쓴다
#   2) Nginx 가 보내는 곳을 새 자리로 바꾼다
#   3) 지금 버전은 하던 요청을 마친 뒤 끈다. 지우지 않고 남겨 두어 바로 되돌릴 수 있다
#   새 버전이 안 뜨면 1)에서 멈추므로 손님에게는 아무 일도 없다.
#
#   release.sh deploy     lms-backend:latest 이미지로 새로 띄우기
#   release.sh rollback   직전 버전(꺼 둔 자리)으로 되돌리기
set -euo pipefail

MODE="${1:?deploy 또는 rollback 을 주세요.}"
GREEN_FLAG=/etc/nginx/lms-green-active
HEALTH_TIMEOUT=240
# 챗봇 답변 스트리밍(최대 120초)이 끝날 때까지 기다린다. application.yml 의 timeout-per-shutdown-phase 보다 길게 둔다
DRAIN_TIMEOUT=150

if ! grep -q "$GREEN_FLAG" /etc/nginx/conf.d/lms.conf; then
  echo "Nginx 가 무중단 배포용으로 설정되지 않았습니다. setup-server.sh 를 먼저 실행하세요." >&2
  exit 1
fi

if [[ -f "$GREEN_FLAG" ]]; then
  OLD=lms-green; NEW=lms-blue; NEW_PORT=8080
else
  OLD=lms-blue; NEW=lms-green; NEW_PORT=8081
fi
HOST="$(awk '$1 == "server_name" {sub(";", "", $2); print $2; exit}' /etc/nginx/conf.d/lms.conf)"

exists() { sudo docker container inspect "$1" >/dev/null 2>&1; }
running() { [[ "$(sudo docker container inspect -f '{{.State.Running}}' "$1" 2>/dev/null)" == true ]]; }

wait_until_up() {
  local deadline=$((SECONDS + HEALTH_TIMEOUT))
  while ((SECONDS < deadline)); do
    running "$NEW" || return 1
    if curl -fsS -m 5 "http://127.0.0.1:$NEW_PORT/actuator/health" 2>/dev/null | grep -q '"UP"'; then
      return 0
    fi
    sleep 2
  done
  return 1
}

# 파일 하나로 바로 바뀐다. 이미 들어온 요청은 원래 자리에서 끝난다
point_nginx_to() {
  if [[ "$1" == lms-green ]]; then sudo touch "$GREEN_FLAG"; else sudo rm -f "$GREEN_FLAG"; fi
}

echo "   지금: $OLD -> 새로: $NEW"
if [[ "$MODE" == deploy ]]; then
  sudo docker rm -f "$NEW" >/dev/null 2>&1 || true
  # 코어가 하나라, 새 버전이 켜지는 동안에는 지금 버전이 CPU 를 먼저 쓰게 한다
  sudo docker run -d --name "$NEW" --cpu-shares 256 \
    --env-file /opt/lms/.env \
    -v /opt/lms/wallet:/app/wallet:ro \
    -p "127.0.0.1:$NEW_PORT:8080" \
    lms-backend:latest >/dev/null
elif [[ "$MODE" == rollback ]]; then
  exists "$NEW" || { echo "되돌릴 직전 버전이 없습니다." >&2; exit 1; }
  sudo docker update --cpu-shares 256 "$NEW" >/dev/null
  sudo docker start "$NEW" >/dev/null
else
  echo "모르는 명령: $MODE" >&2
  exit 1
fi

if ! wait_until_up; then
  echo "   새 버전이 정상으로 뜨지 않아 넘기지 않았습니다. 손님은 지금 버전을 그대로 씁니다. 로그:" >&2
  sudo docker logs --tail 80 "$NEW" >&2 || true
  sudo docker stop -t 10 "$NEW" >/dev/null || true
  exit 1
fi
# 첫 손님이 느리지 않게 미리 몇 번 불러 둔다
for _ in $(seq 1 20); do
  curl -fsS -m 5 -o /dev/null "http://127.0.0.1:$NEW_PORT/api/public/classrooms" || true
done
sudo docker update --cpu-shares 1024 --restart unless-stopped "$NEW" >/dev/null

echo "   새 버전 정상 기동. 접속을 넘깁니다"
if ! point_nginx_to "$NEW" || ! { sleep 1; curl -fsS -m 10 -o /dev/null --resolve "$HOST:443:127.0.0.1" "https://$HOST/api/public/classrooms"; }; then
  echo "   접속을 넘기지 못해 $OLD 로 되돌립니다" >&2
  point_nginx_to "$OLD" || true
  sudo docker stop -t "$DRAIN_TIMEOUT" "$NEW" >/dev/null || true
  exit 1
fi

if running "$OLD"; then
  echo "   $OLD 이 하던 요청을 마치기를 기다립니다"
  # Spring 은 처리 중인 요청과 알림 발송을 마친 뒤 꺼진다 (graceful shutdown)
  sleep 2
  sudo docker stop -t "$DRAIN_TIMEOUT" "$OLD" >/dev/null
fi
sudo docker image prune -f >/dev/null
echo "   완료: $NEW 이 접속을 받고 있습니다. 직전 버전 $OLD 은 꺼 두었습니다 (되돌리기: rollback.sh)"
