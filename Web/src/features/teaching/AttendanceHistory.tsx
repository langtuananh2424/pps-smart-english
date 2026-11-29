import { Section } from '../admin/ui'
import { useAttendanceHistory } from './scheduleApi'
import { ATT_LABEL, fmtDate, fmtHM } from './scheduleFormat'
import { Gate } from './ui'

// Lịch sử sửa điểm danh: người sửa, thời điểm, trạng thái cũ -> mới và ghi chú.
export function AttendanceHistory({ classId, id, names }: { classId: number; id: number; names: Map<number, string> }) {
  const q = useAttendanceHistory(classId, id, true)
  return (
    <Section title="Lịch sử sửa điểm danh">
      <Gate q={q}>
        {(list) =>
          list.length === 0 ? (
            <p className="font-semibold text-ink-secondary">Chưa có lần sửa nào.</p>
          ) : (
            <ul className="flex flex-col gap-2">
              {list.map((c, n) => (
                <li key={n} className="rounded-md border border-line-brand p-3 font-semibold text-ink">
                  <span className="font-extrabold">{names.get(c.userId) ?? `Học viên #${c.userId}`}</span>: {ATT_LABEL[c.oldStatus]} → {ATT_LABEL[c.newStatus]}
                  {(c.oldNote || c.newNote) && <span className="block text-sm text-ink-secondary">Ghi chú: {c.oldNote || '—'} → {c.newNote || '—'}</span>}
                  <span className="block text-sm text-ink-secondary">{c.changedByName ?? `Người dùng #${c.changedBy}`} · {fmtDate(c.changedAt)} {fmtHM(c.changedAt)}</span>
                </li>
              ))}
            </ul>
          )
        }
      </Gate>
    </Section>
  )
}
