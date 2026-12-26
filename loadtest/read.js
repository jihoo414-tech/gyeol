// 조회 화면을 하나씩 차례로 재서 응답 시간(p95), 초당 처리량, 오류율을 비교합니다.
import http from 'k6/http';
import { check } from 'k6';
import { BASE_URL, login, summarize } from './lib.js';

const VUS = Number(__ENV.VUS || 10);
const SECONDS = Number(__ENV.SECONDS || 8);
// 느린 대상은 측정 시간이 끝난 뒤에도 요청이 남으므로, 다음 대상과 겹치지 않게 GAP을 늘립니다.
const GAP = Number(__ENV.GAP || 3);
const PRODUCTS = 20000;

const day = (ago) => new Date(Date.now() + 9 * 3600e3 - ago * 86400e3).toISOString().slice(0, 10);
const product = () => 1 + Math.floor(Math.random() ** 3 * PRODUCTS);

const targets = {
  list: () => '/api/products',
  list_category: () => '/api/products?category=TOP&sort=NEWEST',
  list_page50: () => '/api/products?page=50',
  list_filter: () => `/api/products?category=TOP&sizes=M&sizes=L&minPrice=30000&maxPrice=90000&brandId=${1 + (__ITER % 200)}&brandId=7`,
  list_size: () => '/api/products?category=PANTS&sizes=30&sort=PRICE_ASC',
  search: () => `/api/products?q=${encodeURIComponent('니트')}`,
  filters: () => '/api/products/filters?category=TOP',
  brands: () => '/api/brands',
  detail: () => `/api/products/${product()}`,
  similar: () => `/api/products/${product()}/similar`,
  ranking_daily: () => '/api/rankings?period=DAILY',
  ranking_weekly: () => '/api/rankings?period=WEEKLY',
  ranking_monthly: () => '/api/rankings?period=MONTHLY',
  sales_30d: () => `/api/admin/sales?from=${day(29)}&to=${day(0)}`,
  sales_365d: () => `/api/admin/sales?from=${day(364)}&to=${day(0)}`,
  sales_stock: () => '/api/admin/sales/stock',
};
// 매출 현황은 관리자만 보므로 두 명만 둡니다.
const vusOf = (name) => (name.startsWith('sales') ? 2 : VUS);
const only = __ENV.ONLY ? __ENV.ONLY.split(',') : Object.keys(targets);

export const options = {
  scenarios: Object.fromEntries(only.map((name, i) => [name, {
    executor: 'constant-vus', vus: vusOf(name), duration: `${SECONDS}s`,
    startTime: `${i * (SECONDS + GAP)}s`, gracefulStop: '30s', exec: 'run', env: { TARGET: name },
  }])),
  thresholds: Object.fromEntries(only.flatMap((name) => [
    [`http_req_duration{scenario:${name}}`, ['p(95)<60000']],
    [`http_reqs{scenario:${name}}`, ['count>0']],
    [`http_req_failed{scenario:${name}}`, ['rate==0']],
  ])),
  summaryTrendStats: ['avg', 'med', 'p(95)', 'max'],
};

export function setup() {
  return only.some((name) => name.startsWith('sales')) ? login('admin@example.com', 'admin-pass-1') : null;
}

export function run(admin) {
  const name = __ENV.TARGET;
  const params = name.startsWith('sales') ? { headers: admin } : {};
  // 상품 상세와 추천은 판매 중지 상품이면 404가 맞습니다.
  params.responseCallback = http.expectedStatuses(200, ...(['detail', 'similar'].includes(name) ? [404] : []));
  check(http.get(http.url`${BASE_URL}${targets[name]()}`, params),
    { '응답 있음': (r) => r.status !== 0 });
}

// 쉬지 않고 요청하므로 초당 처리량은 동시 사용자 수를 평균 응답 시간으로 나눈 값입니다.
export const handleSummary = (data) => summarize(data, only, (name, count, time) => vusOf(name) * 1000 / time.avg);
