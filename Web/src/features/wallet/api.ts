import { useInfiniteQuery, useQuery } from '@tanstack/react-query'
import { api } from '../../lib/api'

export interface Addon { id: number; type: string; name: string; priceVnd: number; aiQuota: number | null }

export interface HistoryEntry {
  id: number
  at: string
  reason: 'PURCHASE' | 'GRADING' | 'REFUND' | 'ACTIVATION_LINK'
  label: string
  source: 'PERIODIC' | 'POOL'
  delta: number
  courseId: number | null
  courseTitle: string | null
}

// Giá lấy từ API sản phẩm (FR-COM-05), chỉ gói nạp lượt.
export const useAddons = () =>
  useQuery({
    queryKey: ['products', 'addons'],
    queryFn: async () => (await api<Addon[]>('/products')).filter((p) => p.type === 'AI_ADDON').sort((a, b) => (a.aiQuota ?? 0) - (b.aiQuota ?? 0)),
  })

export const useQuotaHistory = () =>
  useInfiniteQuery({
    queryKey: ['me', 'quota', 'history'],
    queryFn: ({ pageParam }) =>
      api<{ data: HistoryEntry[]; nextCursor: string | null }>(`/me/quota/history?limit=20${pageParam ? `&cursor=${pageParam}` : ''}`),
    initialPageParam: '',
    getNextPageParam: (last) => last.nextCursor ?? undefined,
  })
