// DUDU-63 후속: 메뉴판 캐시 A/B 를 "한 번의 실행·한 그래프"로 비교
// 같은 서버·같은 600명 부하에서 캐시를  꺼짐 → 켜짐 → 다시 꺼짐  으로 바꾼다 (바뀐 건 스위치 하나뿐)
//
// 준비: 고객 서버를 LOADTEST_ENABLED=true 로 실행 (스위치 API /internal/loadtest 가 생김)
// 실행: k6 run -e INTERNAL_KEY=<backend/.env 의 INTERNAL_API_KEY> -e TARGET=http://localhost:8081 k6/menu-board-ab.js
//   VUS      : 동시 사용자 수 (기본 600)
//   SEGMENT  : 구간 하나 길이, 초 (기본 120 → 꺼짐 2분 / 켜짐 2분 / 꺼짐 2분)
//   STORE_ID : 가게 번호 (기본 80583997 인생식당, 메뉴 157개)
//   GRAFANA  : (선택) 스위치 바꾼 순간을 대시보드에 세로선으로 남김. 예) http://admin:admin@localhost:3000  (로컬 docker-compose 계정)
//
// 시간표 (RAMP 30초 뒤부터 측정)
//   0:00 꺼짐 ──(늘리기 30초)── 0:30 ── 꺼짐 ── 2:30 켜짐 ── 4:30 꺼짐 ── 6:30 줄이기 → 끝나면 다시 켜 둠
import http from 'k6/http';
import { check, sleep } from 'k6';

const TARGET = __ENV.TARGET || 'http://localhost:8081';
const STORE_ID = __ENV.STORE_ID || '80583997';
const VUS = Number(__ENV.VUS || 600);
const RAMP = 30;                                   // 초
const SEGMENT = Number(__ENV.SEGMENT || 120);      // 초
const INTERNAL_KEY = __ENV.INTERNAL_KEY || '';
const GRAFANA = __ENV.GRAFANA || '';
const DASHBOARD_UID = 'ddip-menu-board-ab';

const switchAt = (sec) => ({
  executor: 'per-vu-iterations',
  vus: 1,
  iterations: 1,
  startTime: `${sec}s`,
  exec: 'flip',
});

export const options = {
  scenarios: {
    users: {
      executor: 'ramping-vus',
      exec: 'browse',
      startVUs: 0,
      stages: [
        { duration: `${RAMP}s`, target: VUS },          // 0 → VUS명
        { duration: `${SEGMENT * 3}s`, target: VUS },   // 유지: 꺼짐 / 켜짐 / 꺼짐
        { duration: '10s', target: 0 },
      ],
    },
    off1: { ...switchAt(0), env: { CACHE: 'false' } },
    on: { ...switchAt(RAMP + SEGMENT), env: { CACHE: 'true' } },
    off2: { ...switchAt(RAMP + SEGMENT * 2), env: { CACHE: 'false' } },
  },
  thresholds: {
    'http_req_failed{scenario:users}': ['rate<0.01'],
    'checks{scenario:off1}': ['rate==1'],
    'checks{scenario:on}': ['rate==1'],
    'checks{scenario:off2}': ['rate==1'],
  },
};

function setCache(enabled) {
  const res = http.put(
    `${TARGET}/internal/loadtest/menu-board-cache?enabled=${enabled}&storeId=${STORE_ID}`,
    null,
    { headers: { 'X-Internal-Api-Key': INTERNAL_KEY } },
  );
  check(res, { 'switch 200': (r) => r.status === 200 });
  console.log(`[switch] cache=${enabled} status=${res.status} at ${new Date().toISOString()}`);
  annotate(enabled ? '캐시 켜짐' : '캐시 꺼짐');
}

// Grafana 대시보드에 "지금 스위치 바뀜" 세로선 (GRAFANA 를 줬을 때만)
function annotate(text) {
  if (!GRAFANA) {
    return;
  }
  const res = http.post(`${GRAFANA}/api/annotations`,
    JSON.stringify({ dashboardUID: DASHBOARD_UID, time: Date.now(), tags: ['dudu-63', 'cache-switch'], text }),
    { headers: { 'Content-Type': 'application/json' } });
  if (res.status !== 200) {
    console.warn(`[annotate] 실패 status=${res.status}`);
  }
}

export function setup() {
  if (!INTERNAL_KEY) {
    throw new Error('INTERNAL_KEY 가 없습니다 (-e INTERNAL_KEY=...)');
  }
}

// 손님: 메뉴판 보고 1초 쉬기 (menu-board.js 와 같음)
export function browse() {
  const res = http.get(`${TARGET}/api/customer/stores/${STORE_ID}/menus`);
  check(res, { 'status 200': (r) => r.status === 200 });
  sleep(1);
}

// 스위치: 정해진 시각에 한 번
export function flip() {
  setCache(__ENV.CACHE === 'true');
}

// 끝나면 평소 상태(켜짐)로 돌려 둠
export function teardown() {
  setCache(true);
}
