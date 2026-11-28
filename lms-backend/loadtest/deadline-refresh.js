// 마감 직전 새로고침 폭주 시나리오: 학생 500명이 각자 1초에 2번씩 새로고침 (초당 1,000번)
//
// 실행 전 준비 (부하 테스트 동안만)
//   - 서버 환경 변수 APP_RATELIMIT_LOGINCAPACITY=1000
//     k6 한 대에서 500명이 로그인하므로 IP 단위 로그인 제한을 잠시 풀어 준다
//   - Nginx 의 IP 단위 제한(초당 300건)도 k6 한 대에서 오는 초당 1,500건을 막는다.
//     부하 테스트 IP를 limit_req 에서 빼거나, 같은 VM 안에서 8080 으로 직접 테스트한다
//
// 실행
//   k6 run -e BASE_URL=https://api.example.com -e ADMIN_ID=admin -e ADMIN_PW=... loadtest/deadline-refresh.js
//
// 새로고침 1번 = 화면 하나를 다시 그리는 것
//   - 절반은 메인 화면: GET /api/dashboard (1건)
//   - 절반은 숙제 화면: GET /api/homeworks/{id} + GET /api/homeworks/{id}/submission (2건)
//   그래서 서버가 받는 요청은 초당 약 1,500건이다.
import http from 'k6/http';
import { check, sleep } from 'k6';

const BASE = __ENV.BASE_URL || 'http://localhost:8080';
const STUDENTS = Number(__ENV.STUDENTS || 500);
const REFRESH_PER_SECOND = Number(__ENV.REFRESH_PER_SECOND || 2);
const JSON_HEADERS = { 'Content-Type': 'application/json' };

export const options = {
  setupTimeout: '15m',
  scenarios: {
    deadline_refresh: {
      executor: 'constant-arrival-rate',
      rate: STUDENTS * REFRESH_PER_SECOND,
      timeUnit: '1s',
      duration: __ENV.DURATION || '3m',
      preAllocatedVUs: 600,
      maxVUs: 2000,
    },
  },
  // 통과 기준: 실패율 1% 미만, 95%가 300ms 안에 응답
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<300'],
    'checks{page:dashboard}': ['rate>0.99'],
    'checks{page:homework}': ['rate>0.99'],
  },
};

// 준비 단계에서는 요청이 몰려 429(요청 제한)를 받을 수 있으므로 Retry-After 만큼 쉬었다가 다시 보낸다
function post(url, body, params) {
  for (let attempt = 0; attempt < 20; attempt++) {
    const res = http.post(url, JSON.stringify(body), params);
    if (res.status !== 429) {
      return res;
    }
    sleep(Number(res.headers['Retry-After'] || 1));
  }
  throw new Error(`still rate limited: ${url}`);
}

function login(loginId, password) {
  const res = post(`${BASE}/api/auth/login`, { loginId, password }, { headers: JSON_HEADERS });
  if (res.status !== 200) {
    throw new Error(`login failed for ${loginId}: ${res.status} ${res.body}`);
  }
  return res.cookies.ACCESS_TOKEN[0].value;
}

function authed(token) {
  return { headers: { ...JSON_HEADERS, Cookie: `ACCESS_TOKEN=${token}` } };
}

// 테스트 데이터: 선생님 1명, 반 1개, 학생 N명, 마감 30분 전인 숙제 1개
export function setup() {
  const runId = Date.now().toString(36);
  const admin = login(__ENV.ADMIN_ID || 'admin', __ENV.ADMIN_PW);
  const teacherId = `lt_t_${runId}`;
  post(`${BASE}/api/members/teachers`, {
    loginId: teacherId, initialPassword: 'loadtest-pass-1', name: '부하테스트', email: 'loadtest@example.com',
  }, authed(admin));
  const teacher = login(teacherId, 'loadtest-pass-1');

  const classroomId = post(`${BASE}/api/classrooms`, { name: `부하테스트 ${runId}` }, authed(teacher)).json('id');

  const loginIds = [];
  for (let i = 0; i < STUDENTS; i++) {
    const loginId = `lt_${runId}_${i}`;
    post(`${BASE}/api/members/students`, {
      loginId, initialPassword: 'student-pass-1', name: `학생${i}`,
    }, authed(teacher));
    loginIds.push(loginId);
  }
  for (let i = 0; i < loginIds.length; i += 100) {
    post(`${BASE}/api/classrooms/${classroomId}/students`, { loginIds: loginIds.slice(i, i + 100) }, authed(teacher));
  }

  const now = new Date(Date.now() + 9 * 3600 * 1000); // 서버는 한국 시간 기준
  const iso = (d) => d.toISOString().slice(0, 19);
  const homeworkId = post(`${BASE}/api/classrooms/${classroomId}/homeworks`, {
    title: '마감 30분 전 숙제', maxPhotos: 3,
    publishAt: iso(new Date(now.getTime() - 3600 * 1000)),
    dueAt: iso(new Date(now.getTime() + 30 * 60 * 1000)),
  }, authed(teacher)).json('id');

  const tokens = loginIds.map((id) => login(id, 'student-pass-1'));
  return { tokens, homeworkId };
}

export default function (data) {
  const token = data.tokens[Math.floor(Math.random() * data.tokens.length)];
  if (Math.random() < 0.5) {
    const res = http.get(`${BASE}/api/dashboard`, { ...authed(token), tags: { page: 'dashboard' } });
    check(res, { 'dashboard 200': (r) => r.status === 200 }, { page: 'dashboard' });
  } else {
    const responses = http.batch([
      ['GET', `${BASE}/api/homeworks/${data.homeworkId}`, null, { ...authed(token), tags: { page: 'homework' } }],
      ['GET', `${BASE}/api/homeworks/${data.homeworkId}/submission`, null, { ...authed(token), tags: { page: 'homework' } }],
    ]);
    check(responses[0], { 'homework 200': (r) => r.status === 200 }, { page: 'homework' });
    check(responses[1], { 'my submission 200/204': (r) => r.status === 200 || r.status === 204 }, { page: 'homework' });
  }
}
