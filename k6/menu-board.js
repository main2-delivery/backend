// DUDU-63 메뉴판 부하 테스트 (캐시 Before/After 비교용)
// 실행 (로컬 k6): k6 run -e VUS=600 -e HOLD=3m -e TARGET=http://localhost:8081 k6/menu-board.js
// 실행 (Docker):  docker compose run --rm -e VUS=600 k6 run /scripts/menu-board.js
//   VUS      : 동시 사용자 수 (기본 600)
//   RAMP     : 늘리는 시간 (기본 30s)
//   HOLD     : 유지 시간 (기본 3m)
//   STORE_ID : 가게 번호 (기본 80583997 인생식당, 메뉴 157개)
import http from 'k6/http';
import { check, sleep } from 'k6';

const TARGET = __ENV.TARGET || 'http://host.docker.internal:8081';
const STORE_ID = __ENV.STORE_ID || '80583997';
const VUS = Number(__ENV.VUS || 600);
const RAMP = __ENV.RAMP || '30s';   // 늘리는 시간
const HOLD = __ENV.HOLD || '3m';    // 유지 시간 (병목을 계속 유지)

export const options = {
  stages: [
    { duration: RAMP, target: VUS },   // 0 → VUS명
    { duration: HOLD, target: VUS },   // VUS명 유지 ← 여기가 측정 구간
    { duration: '10s', target: 0 },    // 줄이기
  ],
  thresholds: {
    http_req_failed: ['rate<0.01'],
  },
};

export default function () {
  const res = http.get(`${TARGET}/api/customer/stores/${STORE_ID}/menus`);
  check(res, { 'status 200': (r) => r.status === 200 });
  sleep(1);   // 메뉴판 보고 1초 쉬기 (사람처럼)
}