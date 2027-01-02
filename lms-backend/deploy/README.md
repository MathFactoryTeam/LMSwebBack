# 배포 순서 (OCI VM 한 대 + Autonomous DB + AWS S3)

```
브라우저 ──> journey-archive.vercel.app (Next.js)
                 │  /api/* 를 서버로 중계 (rewrite)
                 ▼
          https://<IP>.sslip.io  Nginx :443 ──> Spring :8080 또는 :8081 (127.0.0.1만)
                                                   ├─> Autonomous DB (지갑)
                                                   ├─> S3 사진 버킷 (업로드·조회는 브라우저 ↔ S3 직접)
                                                   └─> Anthropic API (챗봇)
```

도메인이 없어서 서버 주소는 공인 IP로 만든 `sslip.io` 이름을 쓴다. IP가 `140.245.1.2` 이면 `140-245-1-2.sslip.io` 이다.

## 처음 한 번

| # | 할 일 | 누가 | 어디서 |
|---|---|---|---|
| 1 | OCI 보안 목록(Security List)에 TCP 80, 443 인바운드 열기 | Claude | OCI Cloud Shell |
| 2 | 서버 준비: `sudo bash setup-server.sh <IP>.sslip.io [이메일]` | Claude | 서버 (SSH) |
| 3 | `lms-backend/.env.example` 을 `.env` 로 복사해 비밀값 채우기 | **직접** | 내 PC |
| 4 | DB 지갑 zip 을 `lms-backend/wallet/` 에 두기 | **직접** (다운로드 비밀번호 입력) | OCI 콘솔 |
| 5 | `bash deploy/push-secrets.sh <IP>` | Claude 또는 직접 | 내 PC (Git Bash) |
| 6 | `bash deploy/deploy.sh <IP>` | Claude 또는 직접 | 내 PC (Git Bash) |
| 7 | 프론트 `next.config.ts` 에 `/api/:path*` → `https://<IP>.sslip.io/api/:path*` rewrite 추가 | Claude | 프론트 저장소 |

`setup-server.sh` 를 서버로 보내려면 `deploy/` 폴더째 올린다:
`scp -i ~/.ssh/oci_lms -r deploy ubuntu@<IP>:~/` 후 `cd ~/deploy && sudo bash setup-server.sh ...`

## 코드를 바꿨을 때

```bash
cd lms-backend
bash deploy/deploy.sh <IP>
```

소스를 묶어 서버에서 Docker 이미지로 빌드하고, 접속을 끊지 않고 새 버전으로 넘긴다 (블루그린).

1. 비어 있는 자리(`lms-blue` 8080 / `lms-green` 8081)에 새 버전을 띄운다. 그동안 지금 버전이 계속 접속을 받는다.
2. `/actuator/health` 가 `UP` 이면 접속을 새 자리로 넘긴다 (`/etc/nginx/lms-green-active` 파일이 있으면 green, 없으면 blue. Nginx 를 다시 읽지 않는다). `UP` 이 안 되면 넘기지 않고 끝낸다.
3. 옛 버전은 처리 중인 요청을 마친 뒤 꺼지고, 되돌릴 수 있게 남는다.

방금 배포한 버전에 문제가 있으면 직전 버전으로 되돌린다 (DB 변경은 되돌리지 않는다):

```bash
bash deploy/rollback.sh <IP>
```

**DB 마이그레이션은 직전 버전이 그대로 돌아가게 쓴다.** 넘기는 동안 두 버전이 같은 DB를 쓰기 때문이다.
컬럼 추가는 NULL 허용이거나 DEFAULT 를 준다. 컬럼을 지우거나 이름을 바꾸는 일은, 새 버전이 그 컬럼을 안 쓰게 먼저 배포하고 다음 배포에서 한다.

커밋하지 않은 변경도 함께 올라가고, `.gitignore` 에 걸린 파일(.env, secrets/, wallet/)은 올라가지 않는다.

## .env 체크리스트

| 변수 | 값을 얻는 곳 |
|---|---|
| `DB_URL` | 지갑 zip 안 `tnsnames.ora` 의 `..._tp` 이름 |
| `DB_USERNAME` / `DB_PASSWORD` | DB 만들 때 앱 전용 사용자로 따로 만든 계정 |
| `JWT_SECRET` | `openssl rand -base64 48` 로 직접 생성 |
| `AWS_ACCESS_KEY_ID` / `AWS_SECRET_ACCESS_KEY` | `secrets/` 의 lms-server 액세스 키 .csv |
| `LLM_API_KEY` | Anthropic Console → API Keys |
| `ADMIN_PASSWORD` | 직접 정한 강한 비밀번호 (첫 로그인 후 변경) |
| 나머지 | `.env.example` 에 이미 이 배포에 맞는 값이 들어 있다 |

## 알아 둘 점

- 프론트가 중계하므로 서버가 보는 접속 IP는 Vercel 서버의 IP다. IP 기준 요청 제한(Nginx, 로그인)은 사용자 전체가 나눠 쓰게 되지만, 50명 규모에서는 한도가 넉넉하다.
- HTTPS 인증서는 90일마다 자동 갱신된다. 갱신할 때 Nginx 가 몇 초 멈춘다.
- 서버 로그: `ssh -i ~/.ssh/oci_lms ubuntu@<IP> 'sudo docker logs --tail 200 $(sudo docker ps -qf name=lms-)'`
