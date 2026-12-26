import { Status } from '../../../components/staff'
import { SKILL_LABEL } from '../cms/exams/api'
import type { PlacementSession } from './api'

// Mặc định D-263: Nói, Nghe, Đọc, Viết; kỹ năng ngoài danh sách (Ngữ pháp) xếp cuối.
const DEFAULT_ORDER = ['SPEAKING', 'LISTENING', 'READING', 'WRITING', 'GRAMMAR']
export const fullOrder = (order?: string[] | null) => [...(order ?? []), ...DEFAULT_ORDER.filter((s) => !order?.includes(s))]
export const orderText = (order?: string[] | null) => fullOrder(order).map((s) => SKILL_LABEL[s] ?? s).join(' → ')

export const usesText = (s: PlacementSession) => `${s.usedCount}/${s.maxUses || 'không giới hạn'}`

export function SessionState({ session: s }: { session: PlacementSession }) {
  if (s.closedAt) return <Status tone="danger">Đã đóng</Status>
  if (Date.parse(s.expiresAt) <= Date.now()) return <Status tone="neutral">Hết hạn</Status>
  if (s.maxUses > 0 && s.usedCount >= s.maxUses) return <Status tone="warning">Đủ người</Status>
  return <Status tone="success">Đang mở</Status>
}
