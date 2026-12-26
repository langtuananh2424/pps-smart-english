import { Status, type StatusTone } from '../../../components/staff'
import { formatBand } from '../../courses/format'
import { levelLabel } from '../../placement/labels'
import type { AttemptState, PlacementRow } from './api'

export const NO_NAME = 'Chưa có tên'
export const linkName = (l: { id: number; note: string | null }) => l.note?.trim() || `Link #${l.id}`
export const scoreText = (band: number | null | undefined, level: PlacementRow['overallLevel'] | undefined) =>
  band != null ? `Band ${formatBand(band)}` : level != null ? levelLabel(level) : '—'

export const ATTEMPT_STATE: Record<AttemptState, { label: string; tone: StatusTone }> = {
  IN_PROGRESS: { label: 'Đang làm', tone: 'warning' },
  NEED_WRITING: { label: 'Chưa làm Viết', tone: 'neutral' },
  NEED_SESSION: { label: 'Chưa chọn ca', tone: 'neutral' },
  BOOKED: { label: 'Đã chọn ca', tone: 'neutral' },
  WRITING: { label: 'Đang viết', tone: 'warning' },
  GRADING: { label: 'Chờ chấm', tone: 'warning' },
  SPEAKING: { label: 'Chờ thi Nói', tone: 'warning' },
  ABSENT: { label: 'Vắng Nói', tone: 'danger' },
  DONE: { label: 'Xong', tone: 'success' },
}
export const AttemptStatus = ({ status }: { status: AttemptState }) => <Status tone={ATTEMPT_STATE[status].tone}>{ATTEMPT_STATE[status].label}</Status>
