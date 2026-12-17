import { useMutation, useQueryClient } from '@tanstack/react-query'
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

export const useAccounts = (params: { q: string; role: string; status: string }, page: number) =>
  usePagedList<Account>('accounts', '/admin/accounts', params, page)

// Khóa cần lý do (nằm trong body, backend ghi vào nhật ký); mở khóa không cần.
export function useAccountLock(mode: 'lock' | 'unlock') {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: ({ id, reason }: { id: number; reason?: string }) =>
      api<Account>(`/admin/users/${id}/${mode}`, { method: 'POST', body: JSON.stringify(mode === 'lock' ? { reason } : {}) }),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['admin', 'accounts'] }),
  })
}
