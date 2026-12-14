#!/usr/bin/env bash
# OCI Ubuntu 24.04 (ARM) 서버를 처음 한 번 준비한다.
#   Docker, Nginx, HTTPS 인증서(Let's Encrypt), 방화벽(80/443), 스왑, 시간대
#
# 사용법 (서버에서):
#   sudo bash setup-server.sh <호스트이름> [인증서 알림 받을 이메일]
#   예) sudo bash setup-server.sh 140-245-1-2.sslip.io me@example.com
#
# 호스트이름은 도메인이 없을 때 공인 IP로 만든 sslip.io 주소를 쓴다 (점 대신 하이픈).
# 이메일을 주면 Let's Encrypt 가입 약관(Subscriber Agreement)에 동의하고 그 주소로 만료 알림을 받는다.
# 여러 번 실행해도 안전하다.
set -euo pipefail

HOST="${1:?호스트이름을 주세요. 예) 140-245-1-2.sslip.io}"
EMAIL="${2:-}"
SRC_DIR="$(cd "$(dirname "$0")" && pwd)"

if [[ $EUID -ne 0 ]]; then
  echo "sudo 로 실행해 주세요." >&2
  exit 1
fi

echo "== 1/7 시간대와 패키지"
timedatectl set-timezone Asia/Seoul
export DEBIAN_FRONTEND=noninteractive
apt-get update -y
apt-get install -y docker.io nginx certbot unzip curl netfilter-persistent iptables-persistent
systemctl enable --now docker
usermod -aG docker ubuntu || true

echo "== 2/7 스왑 2GB (서버에서 Gradle 빌드할 때 메모리 부족 방지)"
if ! swapon --show | grep -q /swapfile; then
  fallocate -l 2G /swapfile
  chmod 600 /swapfile
  mkswap /swapfile
  swapon /swapfile
  grep -q '^/swapfile' /etc/fstab || echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi

echo "== 3/7 서버 안쪽 방화벽에 80/443 열기"
# OCI Ubuntu 이미지는 iptables 에 22번 외에는 모두 거절(REJECT)하는 규칙이 있다.
# 거절 규칙보다 앞에 넣어야 효과가 있다. (OCI 콘솔의 보안 목록에서도 80/443 을 따로 열어야 한다)
for PORT in 80 443; do
  if ! iptables -C INPUT -p tcp -m state --state NEW --dport "$PORT" -j ACCEPT 2>/dev/null; then
    REJECT_LINE=$(iptables -L INPUT --line-numbers -n | awk '$2=="REJECT" {print $1; exit}')
    if [[ -n "$REJECT_LINE" ]]; then
      iptables -I INPUT "$REJECT_LINE" -p tcp -m state --state NEW --dport "$PORT" -j ACCEPT
    else
      iptables -A INPUT -p tcp -m state --state NEW --dport "$PORT" -j ACCEPT
    fi
  fi
done
netfilter-persistent save

echo "== 4/7 앱 폴더 /opt/lms"
install -d -m 755 -o ubuntu -g ubuntu /opt/lms
install -d -m 700 -o ubuntu -g ubuntu /opt/lms/wallet
install -d -m 755 -o ubuntu -g ubuntu /opt/lms/src

echo "== 5/7 HTTPS 인증서 (Let's Encrypt)"
if [[ ! -f "/etc/letsencrypt/live/$HOST/fullchain.pem" ]]; then
  if [[ -n "$EMAIL" ]]; then
    ACCOUNT=(--email "$EMAIL")
  else
    ACCOUNT=(--register-unsafely-without-email)
  fi
  # 80번 포트를 잠깐 certbot 이 쓰도록 Nginx 를 멈춘다. 자동 갱신 때도 같은 방식으로 한다.
  systemctl stop nginx
  certbot certonly --standalone --non-interactive --agree-tos "${ACCOUNT[@]}" -d "$HOST" \
    --pre-hook "systemctl stop nginx" --post-hook "systemctl start nginx"
  systemctl start nginx
fi

echo "== 6/7 Nginx 설정"
rm -f /etc/nginx/sites-enabled/default
sed "s/api\.example\.com/$HOST/g" "$SRC_DIR/nginx-lms.conf" > /etc/nginx/conf.d/lms.conf
nginx -t
systemctl enable nginx
systemctl reload nginx

echo "== 7/7 확인"
docker --version
nginx -v
echo
echo "준비 끝. 다음 단계:"
echo "  1) /opt/lms/.env 와 /opt/lms/wallet/ 을 채운다 (push-secrets.sh)"
echo "  2) 내 PC에서 deploy.sh 로 배포한다"
echo "  외부 확인: https://$HOST/api/... (앱이 뜨기 전에는 502 가 정상)"
