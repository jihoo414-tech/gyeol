import http from 'k6/http';

export const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';

/** 로그인한 세션과 CSRF 값을 요청 헤더로 돌려줍니다. */
export function login(email, password) {
  const jar = http.cookieJar();
  jar.clear(BASE_URL);
  http.get(`${BASE_URL}/api/auth/me`);
  const token = () => jar.cookiesForURL(BASE_URL)['XSRF-TOKEN'][0];
  const res = http.post(`${BASE_URL}/api/auth/login`, JSON.stringify({ email, password }), {
    headers: { 'Content-Type': 'application/json', 'X-XSRF-TOKEN': token() },
  });
  if (res.status !== 200) {
    throw new Error(`로그인 실패: ${res.status} ${res.body}`);
  }
  // 로그인하면 CSRF 값이 바뀌므로 다시 받습니다.
  http.get(`${BASE_URL}/api/auth/me`);
  const cookies = jar.cookiesForURL(BASE_URL);
  jar.clear(BASE_URL);
  return {
    'Content-Type': 'application/json',
    'X-XSRF-TOKEN': cookies['XSRF-TOKEN'][0],
    Cookie: `JSESSIONID=${cookies.JSESSIONID[0]}; XSRF-TOKEN=${cookies['XSRF-TOKEN'][0]}`,
  };
}

/**
 * 시나리오마다 한 줄씩 표로 보여 주고, OUT을 넣으면 파일로도 남깁니다.
 * perSecond는 시나리오의 측정값으로 초당 처리량을 구합니다. 구할 수 없으면 null을 돌려줍니다.
 */
export function summarize(data, names, perSecond, filter = '') {
  const line = (name) => {
    const of = (metric, tags = filter) => data.metrics[`${metric}{scenario:${name}${tags}}`]?.values || {};
    const time = of('http_req_duration');
    const rps = perSecond(name, of('http_reqs').count || 0, time);
    const failed = (of('http_req_failed', '').rate || 0) * 100;
    return `| ${name} | ${(time.med || 0).toFixed(0)} | ${(time['p(95)'] || 0).toFixed(0)} | ${rps === null ? '-' : rps.toFixed(1)} | ${failed.toFixed(1)}% |`;
  };
  const checks = data.metrics.checks?.values || { passes: 0, fails: 0 };
  const table = ['| 대상 | 중앙값(ms) | p95(ms) | 초당 처리 | 오류율 |', '|---|---|---|---|---|', ...names.map(line)].join('\n');
  const text = `${table}\n\n확인 ${checks.passes}개 통과, ${checks.fails}개 실패\n`;
  return { stdout: `\n${text}`, ...(__ENV.OUT ? { [__ENV.OUT]: text } : {}) };
}
