import { useInfiniteQuery } from '@tanstack/react-query'
import { api } from '../../../../lib/api'
import type { Page } from '../../api'

// FR-ADM-02: một dòng kết quả của GET /admin/cms/banks (tìm bộ trên toàn CMS).
export interface BankSearchItem {
  id: number
  title: string
  mode: 'PRACTICE' | 'EXAM'
  purpose: string
  isTrial: boolean
  status: 'DRAFT' | 'PUBLISHED'
  questionCount: number
  courseId: number
  courseTitle: string
  topicId: number
  topicTitle: string
  updatedAt: string | null
}

export interface BankSearchParams {
  q: string
  courseId: string
  topicId: string
}

const LIMIT = 20

// Key nằm dưới ['admin','cms'] để mọi lệnh ghi CMS (useCmsWrite) làm mới danh sách.
export const useBankSearch = (params: BankSearchParams, enabled: boolean) =>
  useInfiniteQuery({
    queryKey: ['admin', 'cms', 'bank-search', params],
    queryFn: ({ pageParam }) => {
      const p = new URLSearchParams({ limit: String(LIMIT) })
      if (params.q) p.set('q', params.q)
      if (params.courseId) p.set('courseId', params.courseId)
      if (params.topicId) p.set('topicId', params.topicId)
      if (pageParam) p.set('cursor', pageParam)
      return api<Page<BankSearchItem>>(`/admin/cms/banks?${p}`)
    },
    initialPageParam: '',
    getNextPageParam: (last) => last.nextCursor ?? undefined,
    enabled,
  })

const pad = (n: number) => String(n).padStart(2, '0')

// dd/MM/yyyy HH:mm theo giờ máy người dùng; thiếu hoặc sai thì '—'.
export function fmtUpdated(iso: string | null | undefined): string {
  const d = iso ? new Date(iso) : null
  if (!d || Number.isNaN(d.getTime())) return '—'
  return `${pad(d.getDate())}/${pad(d.getMonth() + 1)}/${d.getFullYear()} ${pad(d.getHours())}:${pad(d.getMinutes())}`
}
