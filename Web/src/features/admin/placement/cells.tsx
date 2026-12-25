import { Status } from '../../../components/staff'
import { formatBand } from '../../courses/format'
import { levelLabel } from '../../placement/labels'
import type { PlacementRow } from './api'

export const NO_NAME = 'Chưa có tên'
export const scoreText = (band: number | null | undefined, level: PlacementRow['overallLevel'] | undefined) =>
  band != null ? `Band ${formatBand(band)}` : level != null ? levelLabel(level) : '—'
export const AttemptStatus = ({ status }: { status: PlacementRow['status'] }) =>
  status === 'SUBMITTED' ? <Status tone="success">Đã nộp</Status> : <Status tone="warning">Đang làm</Status>
