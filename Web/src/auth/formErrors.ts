import type { FieldValues, Path, UseFormSetError } from 'react-hook-form'
import { ApiError } from '../lib/api'

export const NETWORK_ERROR = 'Không kết nối được máy chủ, vui lòng thử lại.'

// SEC-02: backend trả details.retryAfterSeconds khi chặn vì thử quá nhiều; báo rõ thời gian chờ.
export function waitText(seconds: number): string {
  if (seconds < 60) return `${Math.max(1, Math.ceil(seconds))} giây`
  return `${Math.ceil(seconds / 60)} phút`
}

export function rateLimitMessage(e: ApiError): string | null {
  if (e.status !== 429) return null
  const s = (e.details as { retryAfterSeconds?: unknown } | undefined)?.retryAfterSeconds
  return typeof s === 'number' && s > 0
    ? `Bạn đã thử quá nhiều lần. Vui lòng thử lại sau ${waitText(s)}.`
    : 'Bạn đã thử quá nhiều lần. Vui lòng thử lại sau ít phút.'
}

// Lỗi field của backend (details: {field: message}) gắn vào ô tương ứng; không gắn được thì trả message chung.
export function applyApiError<T extends FieldValues>(e: unknown, setError: UseFormSetError<T>, fields: readonly string[]): string {
  if (!(e instanceof ApiError)) return NETWORK_ERROR
  const limited = rateLimitMessage(e)
  if (limited) return limited
  let matched = false
  if (e.details && typeof e.details === 'object') {
    for (const [k, msg] of Object.entries(e.details)) {
      if (fields.includes(k) && typeof msg === 'string') {
        setError(k as Path<T>, { message: msg })
        matched = true
      }
    }
  }
  return matched ? '' : e.message
}
