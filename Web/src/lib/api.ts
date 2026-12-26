import { getLang } from './lang'

// Access token chỉ giữ trong bộ nhớ; refresh token là cookie httpOnly do backend đặt.
export interface SessionUser {
  id: number
  displayName: string
  role: string
  roleName?: string // tên hiển thị của role (bảng roles); có thể vắng
  setupRequired?: boolean // FR-AUTH-04: tài khoản giáo vụ cấp, chưa đổi mật khẩu tạm / xác nhận ngày sinh
}
export interface AuthResponse {
  accessToken: string
  expiresIn: number
  user: SessionUser
}

export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    message: string,
    readonly details?: unknown,
  ) {
    super(message)
  }
}

const BASE = '/api'
let accessToken: string | null = null
let onSessionLost: () => void = () => {}

export const setAccessToken = (t: string | null) => {
  accessToken = t
}
export const setSessionLostHandler = (fn: () => void) => {
  onSessionLost = fn
}

async function toApiError(res: Response): Promise<ApiError> {
  const body = await res.json().catch(() => null)
  const e = body?.error
  return new ApiError(
    res.status,
    e?.code ?? 'UNKNOWN',
    e?.message ?? 'Có lỗi xảy ra, vui lòng thử lại.',
    e?.details,
  )
}

function send(path: string, init: RequestInit = {}) {
  const headers = new Headers(init.headers)
  headers.set('Accept-Language', getLang()) // backend chọn ngôn ngữ câu lỗi
  if (init.body && !(init.body instanceof FormData)) headers.set('Content-Type', 'application/json') // FormData tự đặt boundary
  if (accessToken) headers.set('Authorization', `Bearer ${accessToken}`)
  return fetch(BASE + path, { ...init, headers, credentials: 'include' })
}

async function parse<T>(res: Response): Promise<T> {
  if (!res.ok) throw await toApiError(res)
  // 204 và 202 (forgot-password) không có body.
  const text = res.status === 204 ? '' : await res.text()
  return (text ? JSON.parse(text) : undefined) as T
}

// Gộp các lần refresh đồng thời: refresh token xoay vòng, gọi hai lần sẽ làm hỏng phiên.
let refreshing: Promise<AuthResponse> | null = null
export function refreshSession(): Promise<AuthResponse> {
  refreshing ??= send('/auth/refresh', { method: 'POST' })
    .then((res) => parse<AuthResponse>(res))
    .then((auth) => {
      accessToken = auth.accessToken
      return auth
    })
    .finally(() => {
      refreshing = null
    })
  return refreshing
}

// /auth/* đa số là luồng công khai (đăng nhập, refresh...): 401 ở đó là thật, không refresh để khỏi lặp.
// Riêng phiên và đổi mật khẩu cần đăng nhập nên vẫn refresh khi access token hết hạn.
const canRefresh = (path: string) => !path.startsWith('/auth/') || /^\/auth\/(sessions|password)/.test(path)

export async function api<T>(path: string, init?: RequestInit): Promise<T> {
  let res = await send(path, init)
  if (res.status === 401 && canRefresh(path)) {
    try {
      await refreshSession()
    } catch {
      accessToken = null
      onSessionLost()
      throw await toApiError(res)
    }
    res = await send(path, init)
  }
  return parse<T>(res)
}

export const postJson = <T>(path: string, body: unknown) =>
  api<T>(path, { method: 'POST', body: JSON.stringify(body) })

// Không tự refresh khi 401: dùng cho yêu cầu lúc đóng trang.
export const sendKeepalive = (path: string, init: RequestInit) => send(path, { ...init, keepalive: true })

// Gọi thô kèm Bearer cho luồng SSE (EventSource không gửi được header); người gọi tự xử lý lỗi và 401.
export const rawFetch = send
