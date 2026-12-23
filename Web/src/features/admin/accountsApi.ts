import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../lib/api'
import { usePagedList } from './api'

// FR-ADM-07, D-184: quyền user.lock.
export interface Account {
  id: number
  username: string
  email: string | null
  displayName: string | null
  roles: string[]
  status: 'ACTIVE' | 'LOCKED' | 'DELETED'
  createdAt: string
}

export type AccountKind = '' | 'STAFF' | 'STUDENT'

export const isStaffAccount = (a: { roles: string[] }) => a.roles.some((r) => r !== 'STUDENT')

// staffOnly: người chỉ có rbac.manage dùng danh sách nhân sự của FR-ADM-04 (API tài khoản cần user.lock).
export const useAccounts = (p: { q: string; role: string; status: string; kind?: AccountKind }, page: number, staffOnly = false) =>
  usePagedList<Account>(
    staffOnly ? 'users' : 'accounts',
    staffOnly ? '/admin/users' : '/admin/accounts',
    staffOnly ? { q: p.q, role: p.role } : { q: p.q, kind: p.kind ?? '', role: p.role, status: p.status },
    page,
  )

// Danh sách chỉ trả email đã che (NFR-SEC-04), form sửa phải lấy bản đủ.
// staleTime vô hạn: không tải lại đè lên form đang sửa; gcTime 0: đóng là bỏ email khỏi bộ nhớ đệm.
export const useAccountDetail = (id: number) =>
  useQuery({ queryKey: ['admin', 'account', id], queryFn: () => api<Account>(`/admin/users/${id}/account`), retry: false, staleTime: Infinity, gcTime: 0 })

// Làm mới cả khu quản trị: tài khoản hiện ở màn Tài khoản và danh sách người của vai trò.
// Khóa cần lý do (nằm trong body, backend ghi vào nhật ký); mở khóa không cần.
export function useAccountLock(mode: 'lock' | 'unlock') {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: ({ id, reason }: { id: number; reason?: string }) =>
      api<Account>(`/admin/users/${id}/${mode}`, { method: 'POST', body: JSON.stringify(mode === 'lock' ? { reason } : {}) }),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['admin'] }),
  })
}

// Chỉ gửi trường đã đổi; email rỗng = bỏ email.
export interface AccountPatch { displayName?: string; username?: string; email?: string; reason: string }

export function useAccountUpdate(id: number) {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (body: AccountPatch) => api<Account>(`/admin/users/${id}/account`, { method: 'PATCH', body: JSON.stringify(body) }),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['admin'] }),
  })
}

export interface PasswordResetResult { username: string; password: string; expiresAt: string | null }

// gcTime 0: mật khẩu chỉ hiện một lần, đóng hộp thoại là bỏ khỏi bộ nhớ đệm.
export const useAccountPasswordReset = (id: number) =>
  useMutation({
    mutationFn: (reason: string) => api<PasswordResetResult>(`/admin/users/${id}/reset-password`, { method: 'POST', body: JSON.stringify({ reason }) }),
    gcTime: 0,
  })
