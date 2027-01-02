# 여정의 아카이브 백엔드 (학원 LMS)

사진 숙제 제출, 선생님 피드백, 질문과 답변, 알림(사이트 + 선생님 메일), AI 챗봇을 제공하는 Spring Boot API 서버입니다.
설계 배경과 테이블, API 목록은 설계서 문서를 참고하세요.

## 기술 스택

- Java 21, Spring Boot 3.5, Spring Security, Spring Data JPA
- Oracle Autonomous DB (Always Free), Flyway
- AWS S3 (Presigned URL), AWS SES
- JWT (HttpOnly 쿠키)

## 패키지 구조

```
com.academy.lms
├── global        설정, 보안(JWT), 오류 응답, 권한 검사, 캐시(HotCaches), 요청 제한
├── member        로그인, 학생/선생님 계정
├── signup        학생 회원가입 요청, 강사 승인/거절
├── dashboard     메인 화면 통합 API
├── classroom     반 추가/삭제, 수강 등록
├── homework      숙제 (공개 시각, 마감, 사진 장수)
├── submission    사진 제출, 피드백, 버려진 업로드 정리
├── storage       S3 Presigned URL
├── question      질문과 답변
├── notification  사이트 알림, 선생님 메일(즉시/10분 묶음)
└── chat          AI 챗봇 (SSE 스트리밍, 하루 사용 한도)
```

## 실행

### 테스트

H2를 Oracle 호환 모드로 띄워 운영과 같은 마이그레이션을 적용하고, 사진 제출부터 피드백까지 전체 흐름을 확인합니다.

```bash
./gradlew test
```

### 로컬 실행

```bash
# Oracle 컨테이너 (lms_app 계정까지 자동 생성)
docker run -d --name lms-oracle -p 1521:1521 -e ORACLE_PASSWORD=oracle -e APP_USER=lms_app -e APP_USER_PASSWORD=lms_app gvenzl/oracle-free
# 환경 변수 없이 실행된다 (application-local.yml 의 개발용 기본값). 관리자: admin / admin-pass-1234
./gradlew bootRun --args='--spring.profiles.active=local'     # Windows: .\gradlew.bat bootRun --args="--spring.profiles.active=local"
```

사진 업로드까지 확인하려면 실제 S3 버킷(`S3_BUCKET`)과 AWS 자격 증명(`aws configure`)이 필요하고,
버킷 CORS 에 `http://localhost:3000` 의 PUT 을 허용해야 합니다.

### 운영 (OCI VM)

```bash
docker build -t lms-backend .
docker run -d --name lms --env-file .env -v /opt/lms/wallet:/app/wallet:ro -p 127.0.0.1:8080:8080 lms-backend
```

- 8080 포트는 127.0.0.1 에만 열고, 외부 요청은 Nginx(443)가 받아서 넘깁니다.
- 지갑과 `.env` 는 서버에만 두고 저장소에 올리지 않습니다.
- Spring 은 스키마를 바꾸지 않습니다(`ddl-auto: none`). 스키마 변경은 `db/migration` 에 새 Flyway 파일로 추가합니다.

## 사진 제출 흐름 (프론트 연동)

1. `POST /api/homeworks/{id}/submission/upload-urls` 에 사진 형식과 크기를 보내면 사진마다 업로드 URL을 받습니다.
2. 각 URL로 `PUT` 요청을 보내고, 응답의 `headers`(Content-Type)를 그대로 붙입니다.
3. 모두 올린 뒤 `POST /api/homeworks/{id}/submission/complete` 를 호출합니다.
4. 완료 응답에 `rejectedFileIds` 가 있으면 크기나 형식이 맞지 않아 지운 사진입니다.

## 선생님 휴대폰 알림 (웹 푸시)

학생이 질문, 숙제, 가입 요청을 올리면 사이트 알림이 저장되고, 커밋된 뒤 반 담당 선생님이 알림을 켠 기기로 푸시를 보냅니다 (`notification/push`).

- 아이폰은 iOS 16.4 이상에서 LMS 를 홈 화면에 추가하고, 그 아이콘으로 열어 내 정보 > 휴대폰 알림에서 켭니다.
- `GET/PUT /api/push/settings`: 종류별 켜고 끄기, 학생 이름 표시 (기본: 질문과 제출만 켬, 이름 숨김).
- `POST /api/push/devices` 기기 등록, `/devices/status` 확인, `/devices/remove` 해제, `/devices/test` 시험 발송. 선생님만 쓸 수 있습니다.
- 서명 키(VAPID)는 서버가 처음에 한 번 만들어 `push_server_key` 에 둡니다. 이 행을 지우면 모든 기기가 알림을 다시 켜야 합니다.
- 본문은 기기만 풀 수 있게 암호화합니다 (RFC 8291). 등록할 수 있는 주소는 Apple, Google, Mozilla, Microsoft 푸시 서버뿐입니다 (`PushEndpoints`).
- 로컬 프로필에서는 보내지 않고 로그로만 남깁니다 (`app.push.provider: log`).

## 답변 확인 여부

학생이 답변을 화면에서 보면 `POST /api/questions/{id}/answers/seen` 으로 처음 본 시각을 남기고, 선생님 화면에 보여 줍니다. 이 기능이 생기기 전 답변은 `seenTracked: false` 입니다.

## 강의(유튜브)와 학생 내보내기

- `GET/POST /api/classrooms/{id}/lectures`, `GET/PUT/DELETE /api/lectures/{id}`
  - 선생님이 유튜브 주소를 붙여 넣으면 서버가 영상 ID(11자)만 꺼내 저장합니다 (`YouTubeUrls`). 유튜브가 아닌 주소는 400.
  - 요청: `{title, url, description}` (설명은 선택, 2000자까지). 응답: `{id, classroomId, classroomName, title, videoId, description, createdAt, updatedAt}`.
  - 보기: 담당 선생님과 그 반 학생. 올리기, 고치기, 지우기: 담당 선생님. 권한이 없으면 404.
  - 영상은 유튜브에 있으므로, 유튜브에서 "일부 공개"로 올려야 링크를 아는 사람만 볼 수 있습니다. 영상 ID를 아는 사람은 유튜브에서 직접 볼 수 있다는 점은 남습니다.
- `GET /api/classrooms/{id}/candidates?query=&from=`: 반에 넣을 학생 고르기. 가입한 활성 학생 중 이 반에 없는 학생을 이름순 최대 50명 (`hasMore`). `from` 은 내 다른 반 ID로 거르기 (내 반이 아니면 404). 고른 학생은 기존 `POST /api/classrooms/{id}/students` 로 넣는다.
- `DELETE /api/classrooms/{id}/students/{studentId}`: 학생 내보내기. 수강 등록만 지우고 계정과 제출 기록은 남깁니다.

## 이름 바꾸기, 비밀번호 초기화, 선생님 추가

- `PATCH /api/classrooms/{id}` `{name}`: 반 이름 바꾸기. 담당 선생님과 관리자. 내 반이 아니면 404.
- `PATCH /api/members/students/{id}` `{name}`: 학생 이름 바꾸기. 관리자는 모든 학생, 선생님은 내 반 학생만 (아니면 404). 학생은 403.
- `POST /api/members/students/{id}/password-reset`: 학생 비밀번호를 정해진 초기 비밀번호로 바꾸고 `{password}` 로 돌려준다. 권한은 이름 바꾸기와 같다. 학생이 `PATCH /api/auth/password` 로 바꿀 때까지 `/api/dashboard` 의 `me.passwordReset` 이 true 이고, 화면은 로그인하자마자 바꾸라고 안내한다.
- `GET/POST /api/members/teachers`: 선생님 목록, 선생님 계정 추가. 관리자만.
- 이미 보낸 알림 문구에는 바꾸기 전 이름이 그대로 남습니다.

## 휴대폰 번호와 선생님 메모

- 가입할 때 휴대폰 번호가 필수입니다. 숫자만 저장하고(`01012345678`), `010-1234-5678` 처럼 하이픈을 넣어 보내도 됩니다.
- `GET/PATCH /api/me/profile`: 내 정보 보기, 휴대폰 번호 바꾸기. 비밀번호는 `PATCH /api/auth/password`.
- `GET /api/students/{id}`, `PUT /api/students/{id}/note`: 선생님 전용 학생 화면과 메모(부모님 전화번호, 기타 사항).
  - SecurityConfig 에서 TEACHER 만 허용하므로 학생은 자기 ID로도 403 입니다.
  - 내 반(삭제되지 않은 반)에 등록된 학생이 아니면 404 입니다. 메모는 선생님마다 따로 저장됩니다.
  - 메모는 `student_note` 테이블에만 있고, 학생이 부르는 API는 이 테이블을 읽지 않습니다.

## 회원가입과 승인

1. 가입 화면은 `GET /api/public/classrooms` 로 반 목록을 받고, `POST /api/auth/signup` 에 아이디, 비밀번호, 반, 이름을 보냅니다.
2. 승인 전에는 계정이 만들어지지 않습니다. 로그인하면 `SIGNUP_PENDING`(403)이 돌아옵니다.
3. 반 담당 선생님이 `GET /api/signup-requests` 로 대기 목록을 보고 승인 또는 거절합니다. 승인하면 계정과 수강 등록이 함께 만들어집니다.
4. 만 14세 미만 학생은 보호자 동의가 필요합니다. 승인할 때 `guardianConsentConfirmed: true` 로 선생님이 확인했음을 기록합니다.

반 삭제(`DELETE /api/classrooms/{id}`)는 숨김 처리입니다. 숙제, 제출, 질문 기록은 남고, 대기 중인 가입 요청은 거절됩니다.

## 마감 시간 부하 대응

목표: 학생 500명이 각자 1초에 2번 새로고침해도(초당 1,000번) 서버가 멈추지 않는 것.

| 장치 | 하는 일 |
|---|---|
| `GET /api/dashboard` | 메인 화면 데이터를 API 한 번으로 준다. 새로고침 1번 = 요청 1건 |
| 메모리 캐시 (`HotCaches`) | 학생이 새로고침마다 부르는 조회를 10~30초 캐시. 값이 바뀌면 커밋 뒤 바로 지운다 |
| 캐시 조회에 트랜잭션 없음 | 캐시에 있으면 DB 커넥션을 아예 쓰지 않는다 |
| 사용자별 요청 제한 | 30건 연속, 이후 초당 10건. 초당 2번 새로고침은 걸리지 않고, 연타 매크로만 막는다 |
| 커넥션 대기 3초 | DB가 밀리면 요청을 쌓아 두지 않고 503으로 빨리 돌려보낸다 |
| BCrypt 는 트랜잭션 밖 | 로그인과 가입이 몰려도 비밀번호 계산 동안 DB 커넥션을 잡지 않는다 |
| Nginx (`deploy/nginx-lms.conf`) | 연결 재사용, IP 단위 1차 제한, gzip |

프론트에서도 지켜야 할 것:

- 화면 틀은 Vercel 에서 정적으로 내보내고, 데이터만 API로 받는다. 그러면 새로고침해도 Vercel CDN이 화면을 내준다.
- 메인 화면은 `/api/dashboard` 하나만 부른다. 종 아이콘 숫자도 여기 들어 있다.
- 429, 503을 받으면 `Retry-After` 초만큼 기다렸다가 다시 부른다.

### 부하 테스트

```bash
k6 run -e BASE_URL=http://localhost:8080 -e ADMIN_ID=admin -e ADMIN_PW=... loadtest/deadline-refresh.js
```

학생 500명을 만들고 마감 30분 전 숙제를 등록한 뒤, 3분 동안 초당 1,000번 새로고침(요청 약 1,500건)을 보냅니다.
실패율 1% 미만, 95% 응답 300ms 이내를 통과 기준으로 둡니다. 실행 전 주의 사항은 스크립트 맨 위에 있습니다.

## 챗봇 스트림

`POST /api/chat` 의 응답은 SSE 입니다. `delta` 이벤트의 글자를 이어 붙이고, `done` 이 오면 끝, `error` 가 오면 오류 문구를 보여 줍니다.
브라우저 `EventSource` 는 POST를 지원하지 않으므로 `fetch` 로 스트림을 읽습니다.
