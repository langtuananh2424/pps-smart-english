import { usePagedList } from '../../api'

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

export type BankSearchParams = { q: string; courseId: string; topicId: string; mode: string; trial: string; status: string }

// Key nằm dưới ['admin','cms'] để mọi lệnh ghi CMS (useCmsWrite) làm mới danh sách.
export const useBankSearch = (params: BankSearchParams, page: number) =>
  usePagedList<BankSearchItem>(['cms', 'bank-search'], '/admin/cms/banks', params, page)

const pad = (n: number) => String(n).padStart(2, '0')

// dd/MM/yyyy HH:mm theo giờ máy người dùng; thiếu hoặc sai thì '—'.
export function fmtUpdated(iso: string | null | undefined): string {
  const d = iso ? new Date(iso) : null
  if (!d || Number.isNaN(d.getTime())) return '—'
  return `${pad(d.getDate())}/${pad(d.getMonth() + 1)}/${d.getFullYear()} ${pad(d.getHours())}:${pad(d.getMinutes())}`
}
