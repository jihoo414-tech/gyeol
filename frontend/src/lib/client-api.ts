export class ApiError extends Error {
  constructor(
    readonly status: number,
    message: string,
  ) {
    super(message);
  }
}

const LOGIN_EXPIRED = "로그인이 풀렸습니다. 다시 로그인해 주세요.";

const csrfToken = () => document.cookie.match(/(?:^|; )XSRF-TOKEN=([^;]*)/)?.[1];

export async function api<T = void>(path: string, method = "GET", body?: unknown): Promise<T> {
  const headers: Record<string, string> = {};
  if (method !== "GET") {
    // 아직 토큰 쿠키가 없으면 가벼운 GET 요청으로 먼저 받습니다.
    if (!csrfToken()) await fetch("/api/auth/me");
    headers["X-XSRF-TOKEN"] = decodeURIComponent(csrfToken() ?? "");
  }
  const isForm = body instanceof FormData;
  // FormData는 브라우저가 구분자를 넣은 Content-Type을 직접 정합니다.
  if (body !== undefined && !isForm) headers["Content-Type"] = "application/json";

  let response: Response;
  try {
    response = await fetch(path, {
      method,
      headers,
      body: body === undefined || isForm ? body : JSON.stringify(body),
    });
  } catch {
    throw new ApiError(0, "서버에 연결하지 못했습니다. 잠시 후 다시 시도해 주세요.");
  }
  const text = await response.text();
  if (!response.ok) {
    // 로그인이 필요한 요청의 401에는 본문이 없습니다. 비밀번호가 틀린 401은 서버가 보낸 문구를 씁니다.
    let message =
      response.status === 401 ? LOGIN_EXPIRED : "요청을 처리하지 못했습니다. 잠시 후 다시 시도해 주세요.";
    try {
      message = JSON.parse(text).message ?? message;
    } catch {
      // 본문이 JSON이 아니면 기본 안내를 보여 줍니다.
    }
    throw new ApiError(response.status, message);
  }
  return (text ? JSON.parse(text) : undefined) as T;
}

export const errorMessage = (error: unknown) =>
  error instanceof ApiError ? error.message : "알 수 없는 문제가 생겼습니다. 다시 시도해 주세요.";

/** 로그인하지 않았거나 로그인이 풀려서 실패했는지. 로그인하다가 비밀번호가 틀린 것은 빼고 봅니다. */
export const needsLogin = (error: unknown) => error instanceof ApiError && error.message === LOGIN_EXPIRED;

/** 로그인하면 지금 보는 화면으로 돌아오는 로그인 주소. 브라우저에서만 부릅니다. */
export const loginHref = () =>
  `/login?next=${encodeURIComponent(window.location.pathname + window.location.search)}`;

/** 로그인 후 돌아갈 주소. 다른 사이트로 보내는 값은 무시합니다. */
export function nextPath() {
  const next = new URLSearchParams(window.location.search).get("next") ?? "/";
  try {
    const url = new URL(next, window.location.origin);
    // "/.//evil.test"은 출처는 같지만 경로가 "//evil.test"가 되어 다른 사이트 주소로 쓰입니다.
    if (url.origin !== window.location.origin || url.pathname.startsWith("//")) return "/";
    return url.pathname + url.search;
  } catch {
    return "/";
  }
}
