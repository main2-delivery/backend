// 가게 목록 조회 성능 측정 (DUDU-38 Before/After)
// 실행: docker compose run --rm k6 run /scripts/store-list.js
import http from 'k6/http';
import { check } from 'k6';

// 고객 서버 주소 (k6는 Docker 안에서 돌아서 내 PC는 host.docker.internal)
const TARGET = __ENV.TARGET || 'http://host.docker.internal:8081';

export const options = {
  vus: 20,           // 동시에 요청하는 가상 사용자 20명
  duration: '30s',   // 30초 동안 계속 요청
  // k6는 기본으로 반복할 때마다 쿠키를 지움 → 로그인 쿠키를 계속 쓰려면 끔
  noCookiesReset: true,
  thresholds: {
    // 로그인은 빼고 가게 목록 요청만 따로 결과를 보려고 name 태그로 나눔
    'http_req_duration{name:stores}': ['p(95)<500'],
    http_req_failed: ['rate<0.01'],
  },
};

// 가상 사용자마다 처음 한 번만 로그인 (쿠키는 k6가 사용자별로 알아서 보관)
let loggedIn = false;

export default function () {
  if (!loggedIn) {
    // 시드 고객 user0001 ~ user0020 (주소가 지역마다 달라서 실제 사용과 비슷함)
    const loginId = 'user' + String(__VU).padStart(4, '0');
    const login = http.post(
      `${TARGET}/api/customer/auth/login`,
      JSON.stringify({ loginId: loginId, password: 'test1234!' }),
      { headers: { 'Content-Type': 'application/json' }, tags: { name: 'login' } },
    );
    check(login, { 'login 200': (r) => r.status === 200 });
    loggedIn = true;
  }

  const res = http.get(`${TARGET}/api/customer/stores?page=0&size=20`, { tags: { name: 'stores' } });
  check(res, { 'stores 200': (r) => r.status === 200 });
}