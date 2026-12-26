// 한 상품에 몰리는 주문, 여러 상품으로 나뉜 주문, 선착순 쿠폰을 차례로 재고 수량이 정확한지 확인합니다.
import http from 'k6/http';
import exec from 'k6/execution';
import { check } from 'k6';
import { BASE_URL, login, summarize } from './lib.js';

const SECONDS = Number(__ENV.SECONDS || 12);
const VUS = Number(__ENV.VUS || 30);
const MEMBERS = 600;
const COUPONS = 200;
const STOCK = 200;

const next = (order) => `${order * (SECONDS + 3)}s`;
const orders = (order, target) => ({
  executor: 'constant-vus', vus: VUS, duration: `${SECONDS}s`, startTime: next(order), exec: 'order',
  env: { TARGET: target },
});
const names = ['order_spread', 'order_hot', 'order_soldout', 'coupon'];

export const options = {
  setupTimeout: '3m',
  scenarios: {
    order_spread: orders(0, 'spread'),
    order_hot: orders(1, 'hot'),
    // 재고 200개를 600번 주문합니다.
    order_soldout: { executor: 'shared-iterations', vus: VUS, iterations: STOCK * 3, startTime: next(2), exec: 'order',
      env: { TARGET: 'soldout' } },
    coupon: { executor: 'shared-iterations', vus: 100, iterations: MEMBERS, startTime: next(3), exec: 'coupon' },
  },
  thresholds: {
    checks: ['rate==1'],
    ...Object.fromEntries(names.flatMap((name) => [
      [`http_req_duration{scenario:${name},step:main}`, ['p(95)<60000']],
      [`http_reqs{scenario:${name},step:main}`, ['count>0']],
      [`http_req_failed{scenario:${name}}`, ['rate==0']],
    ])),
  },
  summaryTrendStats: ['med', 'p(95)', 'max'],
};

const post = (path, body, params) => http.post(`${BASE_URL}${path}`, JSON.stringify(body), params);

export function setup() {
  const admin = login('admin@example.com', 'admin-pass-1');
  const members = Array.from({ length: MEMBERS }, (_, i) => login(`load${i + 1}@example.com`, 'load-pass-1'));
  const product = (name, stock) => {
    const created = post('/api/admin/products', {
      product: { brand: '브랜드 001', name, subCategory: 'TSHIRT', description: '부하 테스트용 상품입니다.',
        listPrice: 30000, discountRate: 0, colorHex: '#000000' },
      options: [{ size: 'M', stock }],
    }, { headers: admin });
    if (created.status !== 201) {
      throw new Error(`상품 등록 실패: ${created.status} ${created.body}`);
    }
    const id = created.json('id');
    return { id, optionId: http.get(`${BASE_URL}/api/products/${id}`).json('options.0.id') };
  };
  const coupon = post('/api/admin/coupons', {
    name: '부하 테스트 쿠폰', discountType: 'FIXED', discountValue: 1000, minOrderPrice: 0, totalQuantity: COUPONS,
    expiresAt: new Date(Date.now() + 3600e3).toISOString(),
  }, { headers: admin }).json('id');
  return { admin, members, coupon, hot: product('몰리는 상품', 99999), soldout: product('곧 품절될 상품', STOCK),
    spread: Array.from({ length: 100 }, (_, i) => product(`나뉜 상품 ${i}`, 99999)) };
}

/** 장바구니에 담고 바로 주문합니다. 표에는 주문 요청만 넣습니다. */
export function order(data) {
  const target = __ENV.TARGET;
  const { optionId } = target === 'spread' ? data.spread[Math.floor(Math.random() * data.spread.length)] : data[target];
  // 같은 회원이 겹치면 장바구니도 겹치므로 VU마다 다른 회원을 씁니다.
  const headers = data.members[(exec.vu.idInTest - 1) % data.members.length];
  const statuses = http.expectedStatuses(200, 201, 409);
  const added = post('/api/cart', { optionId, quantity: 1 }, { headers, responseCallback: statuses });
  if (added.status !== 201) {
    return;
  }
  const line = http.get(`${BASE_URL}/api/cart`, { headers }).json()[0];
  const placed = post('/api/orders', {
    cartItemIds: [line.id], receiverName: '부하테스트', phone: '010-0000-0000', address: '서울시 테스트로 1',
  }, { headers, tags: { step: 'main' }, responseCallback: statuses });
  if (placed.status !== 201) {
    http.del(`${BASE_URL}/api/cart/${line.id}`, null, { headers });
  }
}

export function coupon(data) {
  const headers = data.members[exec.scenario.iterationInTest];
  post(`/api/coupons/${data.coupon}/issue`, {}, {
    headers, tags: { step: 'main' }, responseCallback: http.expectedStatuses(201, 409),
  });
}

/** 재고와 쿠폰이 수량을 넘겨 나가지 않았는지 확인합니다. */
export function teardown(data) {
  const params = { headers: data.admin };
  const issued = http.get(`${BASE_URL}/api/admin/coupons`, params).json().find((c) => c.coupon.id === data.coupon);
  const sold = http.get(`${BASE_URL}/api/rankings?period=DAILY`).json().find((r) => r.product.id === data.soldout.id);
  const left = http.get(`${BASE_URL}/api/products/${data.soldout.id}`).json('options.0.stock');
  check(null, {
    '쿠폰은 수량만큼만 나갔다': () => issued.issuedQuantity === COUPONS,
    '품절 상품은 재고만큼만 팔렸다': () => left === 0 && sold && sold.sold === STOCK,
  });
}

export const handleSummary = (data) => summarize(data, names,
  (name, count) => (['order_spread', 'order_hot'].includes(name) ? count / SECONDS : null), ',step:main');
