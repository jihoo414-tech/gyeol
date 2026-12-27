// 한정 발매 시각에 구매자가 한꺼번에 몰리는 상황을 재고, 그동안 다른 손님의 화면이 느려지는지도 함께 봅니다.
// 서버의 대기열을 켜고(APP_QUEUE_ENABLED=true) 끄고(false) 똑같이 실행해 비교합니다.
import http from 'k6/http';
import exec from 'k6/execution';
import { check, sleep } from 'k6';
import { Counter, Trend } from 'k6/metrics';
import { BASE_URL, login } from './lib.js';

const BUYERS = Number(__ENV.BUYERS || 1000);
const STOCK = Number(__ENV.STOCK || 200);
/** 담은 뒤 주문 버튼을 누를 때까지 배송 정보를 확인하는 시간(초). 이 값의 0.5~1.5배로 흩어집니다. */
const THINK = Number(__ENV.THINK || 0);
/** 다른 손님이 화면을 여는 횟수(초당)와 시간(초) */
const VISITS = Number(__ENV.VISITS || 40);
const SECONDS = Number(__ENV.SECONDS || 30);

const waited = new Trend('time_waited', true);
const finished = new Trend('time_finished', true);
const lastSold = new Trend('time_sold', true);
const sold = new Counter('sold');
const soldOut = new Counter('sold_out');
const polls = new Counter('polls');

export const options = {
  setupTimeout: '3m',
  scenarios: {
    buyers: { executor: 'per-vu-iterations', vus: BUYERS, iterations: 1, maxDuration: '3m', startTime: '3s', exec: 'buy' },
    visitors: { executor: 'constant-arrival-rate', rate: VISITS, duration: `${SECONDS}s`, preAllocatedVUs: 400,
      startTime: '3s', exec: 'visit' },
  },
  thresholds: {
    checks: ['rate==1'],
    ...Object.fromEntries(['join', 'poll', 'cart', 'order', 'visit'].flatMap((step) => [
      [`http_req_duration{step:${step}}`, ['p(95)<600000']],
      [`http_req_failed{step:${step}}`, ['rate<=1']],
      [`http_reqs{step:${step}}`, ['count>=0']],
    ])),
  },
  summaryTrendStats: ['med', 'p(95)', 'max'],
};

const post = (path, body, headers, step) => http.post(`${BASE_URL}${path}`, JSON.stringify(body), {
  headers, tags: { step }, responseCallback: http.expectedStatuses(200, 201, 409), timeout: '120s',
});

export function setup() {
  const admin = login('admin@example.com', 'admin-pass-1');
  const members = Array.from({ length: BUYERS }, (_, i) => login(`load${i + 1}@example.com`, 'load-pass-1'));
  const id = post('/api/admin/products', {
    product: { brand: '브랜드 001', name: '한정 상품', subCategory: 'TSHIRT', description: '부하 테스트용 상품입니다.',
      listPrice: 30000, discountRate: 0, colorHex: '#000000' },
    options: [{ size: 'M', stock: STOCK }],
    release: { opensAt: new Date(Date.now() - 1000).toISOString(), limitPerMember: 1 },
  }, admin, 'setup').json('id');
  // 앞선 실행에서 담고 사지 못한 상품은 새 상품과 섞이지 않도록 옵션 번호로 구분합니다.
  return { members, id, optionId: http.get(`${BASE_URL}/api/products/${id}`).json('options.0.id') };
}

/** 줄을 서서 차례를 기다립니다. 입장하면 true입니다. */
function enter(id, headers) {
  let place = post(`/api/queue/${id}`, {}, headers, 'join').json();
  while (place.status === 'WAITING') {
    sleep(place.pollAfterMs / 1000);
    polls.add(1);
    const next = http.get(`${BASE_URL}/api/queue/${id}/tickets/${place.ticket}`,
      { tags: { step: 'poll', name: 'poll' }, timeout: '120s' });
    if (next.status === 200) place = next.json();
  }
  return place.status === 'ADMITTED';
}

export function buy(data) {
  const headers = data.members[exec.scenario.iterationInTest];
  const start = Date.now();
  const end = (success) => {
    finished.add(Date.now() - start);
    if (success) lastSold.add(Date.now() - start);
    (success ? sold : soldOut).add(1);
  };
  if (!enter(data.id, headers)) return end(false);
  waited.add(Date.now() - start);
  if (post('/api/cart', { optionId: data.optionId, quantity: 1 }, headers, 'cart').status !== 201) return end(false);
  sleep(THINK * (0.5 + Math.random()));
  const line = http.get(`${BASE_URL}/api/cart`, { headers, timeout: '120s' }).json().find((l) => l.productId === data.id);
  const placed = post('/api/orders', {
    cartItemIds: [line.id], receiverName: '부하테스트', phone: '010-0000-0000', address: '서울시 테스트로 1',
  }, headers, 'order');
  return end(placed.status === 201);
}

/** 한정 상품과 상관없는 손님. 상품 목록과 상세를 번갈아 엽니다. */
export function visit() {
  const n = exec.scenario.iterationInTest;
  const path = n % 2 ? `/api/products/${1 + (n * 37) % 20000}` : `/api/products?category=TOP&page=${n % 20}`;
  http.get(`${BASE_URL}${path}`, { tags: { step: 'visit', name: 'visit' }, timeout: '120s',
    responseCallback: http.expectedStatuses(200, 404) });
}

export function teardown(data) {
  const left = http.get(`${BASE_URL}/api/products/${data.id}`).json('options.0.stock');
  check(null, { '재고가 음수가 아니다': () => left >= 0, '재고가 모두 팔렸다': () => left === 0 });
}

export function handleSummary(data) {
  const ms = (values, key) => (values && values[key] !== undefined ? Math.round(values[key]) : '-');
  const row = (label, step) => {
    const time = data.metrics[`http_req_duration{step:${step}}`]?.values;
    const count = data.metrics[`http_reqs{step:${step}}`]?.values.count || 0;
    const failed = (data.metrics[`http_req_failed{step:${step}}`]?.values.rate || 0) * 100;
    return count ? `| ${label} | ${count} | ${ms(time, 'med')} | ${ms(time, 'p(95)')} | ${ms(time, 'max')} | ${failed.toFixed(1)}% |` : null;
  };
  const time = (label, name) => {
    const values = data.metrics[name]?.values;
    return `| ${label} | - | ${ms(values, 'med')} | ${ms(values, 'p(95)')} | ${ms(values, 'max')} | - |`;
  };
  const count = (name) => data.metrics[name]?.values.count || 0;
  const checks = data.metrics.checks?.values || { passes: 0, fails: 0 };
  const text = ['| 대상 | 요청 | 중앙값(ms) | p95(ms) | 최대(ms) | 오류율 |', '|---|---|---|---|---|---|',
    row('줄 서기', 'join'), row('순서 확인', 'poll'), row('담기', 'cart'), row('주문', 'order'), row('다른 손님', 'visit'),
    time('입장까지', 'time_waited'), time('산 회원이 끝난 시각', 'time_sold'), time('모든 회원이 끝난 시각', 'time_finished'),
  ].filter(Boolean).join('\n');
  const out = `${text}\n\n판매 ${count('sold')}개(재고 ${STOCK}개), 못 산 회원 ${count('sold_out')}명, 확인 ${checks.passes}개 통과, ${checks.fails}개 실패\n`;
  return { stdout: `\n${out}`, ...(__ENV.OUT ? { [__ENV.OUT]: out } : {}) };
}
