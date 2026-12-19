export type AuthErrorKind =
  "unauthorized" | "forbidden" | "network" | "invalid_response" | "server";

export class AuthApiError extends Error {
  constructor(
    public readonly kind: AuthErrorKind,
    message: string,
    public readonly status?: number,
  ) {
    super(message);
    this.name = "AuthApiError";
  }
}

async function authFetch(path: string, init: RequestInit = {}): Promise<Response> {
  const headers = new Headers(init.headers);
  headers.set("Accept", "application/json");
  headers.set("X-Requested-With", "XMLHttpRequest");

  try {
    return await fetch(path, {
      ...init,
      headers,
      credentials: "same-origin",
      cache: "no-store",
    });
  } catch {
    throw new AuthApiError("network", "网络异常，请检查连接后重试");
  }
}

async function readJson(response: Response): Promise<Record<string, unknown>> {
  try {
    const data: unknown = await response.json();
    if (!data || typeof data !== "object") throw new Error("not object");
    return data as Record<string, unknown>;
  } catch {
    throw new AuthApiError("invalid_response", "服务返回格式异常", response.status);
  }
}

export async function getCsrfToken(): Promise<string> {
  const res = await authFetch("/api/auth/csrf");
  if (!res.ok) {
    throw new AuthApiError("server", "获取安全令牌失败，请稍后重试", res.status);
  }
  const data = await readJson(res);
  if (typeof data.csrfToken !== "string" || !data.csrfToken) {
    throw new AuthApiError("invalid_response", "安全令牌格式异常", res.status);
  }
  return data.csrfToken;
}

export async function getCurrentAdmin(): Promise<{ username: string } | null> {
  const res = await authFetch("/api/admin/me");
  if (res.status === 401) return null;
  if (res.status === 403) {
    throw new AuthApiError("forbidden", "当前账号没有管理员权限", 403);
  }
  if (!res.ok) {
    throw new AuthApiError("server", "获取登录状态失败，请稍后重试", res.status);
  }
  const data = await readJson(res);
  if (typeof data.username !== "string" || !data.username) {
    throw new AuthApiError("invalid_response", "用户信息格式异常", res.status);
  }
  return { username: data.username };
}

export async function loginAdmin(username: string, password: string): Promise<void> {
  const csrfToken = await getCsrfToken();
  const res = await authFetch("/api/auth/login", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({ username, password, _csrf: csrfToken }).toString(),
  });

  if (res.status === 204) return;
  if (res.status === 401) {
    throw new AuthApiError("unauthorized", "账号或密码错误", 401);
  }
  if (res.status === 403) {
    throw new AuthApiError("forbidden", "安全校验已失效，请重新提交", 403);
  }
  throw new AuthApiError("server", "登录服务异常，请稍后重试", res.status);
}

export async function logoutAdmin(): Promise<void> {
  const csrfToken = await getCsrfToken();
  const res = await authFetch("/api/auth/logout", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({ _csrf: csrfToken }).toString(),
  });

  if (res.status === 204) return;
  if (res.status === 403) {
    throw new AuthApiError("forbidden", "安全校验已失效，请重试", 403);
  }
  throw new AuthApiError("server", "退出登录失败，请稍后重试", res.status);
}
