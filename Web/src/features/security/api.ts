import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, postJson, setAccessToken, type AuthResponse } from '../../lib/api'

// GET /api/auth/sessions (FR-AUTH-02, SEC-09): current = thiết bị đang gọi.
export interface DeviceSession {
  id: number
  deviceLabel: string | null
  createdAt: string
  expiresAt: string
  current: boolean
}

const KEY = ['auth', 'sessions'] as const

export const useSessions = () => useQuery({ queryKey: KEY, queryFn: () => api<DeviceSession[]>('/auth/sessions') })

export function useRevokeSession() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => api<void>(`/auth/sessions/${id}`, { method: 'DELETE' }),
    onSuccess: () => qc.invalidateQueries({ queryKey: KEY }),
  })
}

// Đăng xuất mọi thiết bị kể cả máy này: server xóa cookie, người gọi tự dọn phiên phía client.
export const useRevokeAll = () => useMutation({ mutationFn: () => api<void>('/auth/sessions/revoke-all', { method: 'POST' }) })

// HV-ACC-02: đổi mật khẩu thu hồi các phiên khác và trả phiên mới cho thiết bị này.
export function useChangePassword() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (body: { currentPassword: string; newPassword: string }) => postJson<AuthResponse>('/auth/password', body),
    onSuccess: (a) => {
      setAccessToken(a.accessToken)
      return qc.invalidateQueries({ queryKey: KEY })
    },
  })
}

// Nhãn thiết bị là User-Agent thô; rút ra trình duyệt và hệ điều hành cho dễ đọc.
export function describeDevice(ua: string | null): string {
  if (!ua) return 'Thiết bị không rõ'
  const browser = /Edg\//.test(ua) ? 'Edge'
    : /OPR\/|Opera/.test(ua) ? 'Opera'
    : /Firefox\//.test(ua) ? 'Firefox'
    : /Chrome\//.test(ua) ? 'Chrome'
    : /Safari\//.test(ua) ? 'Safari'
    : /Dart|okhttp|CFNetwork/i.test(ua) ? 'Ứng dụng PPS'
    : null
  const os = /iPhone|iPad|iPod/.test(ua) ? 'iOS'
    : /Android/.test(ua) ? 'Android'
    : /Windows/.test(ua) ? 'Windows'
    : /Mac OS X|Macintosh/.test(ua) ? 'macOS'
    : /Linux/.test(ua) ? 'Linux'
    : null
  if (browser && os) return `${browser} · ${os}`
  return browser ?? os ?? 'Thiết bị khác'
}

// Học viên tự xóa tài khoản (soft delete): gõ lại tên đăng nhập (hoặc email); tài khoản có mật khẩu nhập thêm mật khẩu.
// Server thu hồi mọi phiên và xóa cookie; người gọi tự dọn phiên phía client.
export const useDeleteAccount = () =>
  useMutation({
    mutationFn: (body: { confirmIdentifier: string; password?: string }) => postJson<void>('/auth/account/delete', body),
  })
