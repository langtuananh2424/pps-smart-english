import { DataTable, type Column } from '../../components/staff'
import { useAttendanceHistory, type AttendanceChange } from './scheduleApi'
import { ATT_LABEL, fmtDate, fmtHM } from './scheduleFormat'
import { Gate } from './ui'

// Lịch sử sửa điểm danh: người sửa, thời điểm, trạng thái cũ -> mới và ghi chú.
export function AttendanceHistory({ classId, id, names }: { classId: number; id: number; names: Map<number, string> }) {
  const q = useAttendanceHistory(classId, id, true)
  const columns: Column<AttendanceChange>[] = [
    { key: 'who', header: 'Học viên', render: (c) => names.get(c.userId) ?? `Học viên #${c.userId}` },
    { key: 'status', header: 'Trạng thái', render: (c) => `${ATT_LABEL[c.oldStatus]} → ${ATT_LABEL[c.newStatus]}` },
    { key: 'note', header: 'Ghi chú', render: (c) => (c.oldNote || c.newNote ? `Ghi chú: ${c.oldNote || '—'} → ${c.newNote || '—'}` : '—') },
    { key: 'by', header: 'Người sửa', render: (c) => `${c.changedByName ?? `Người dùng #${c.changedBy}`} · ${fmtDate(c.changedAt)} ${fmtHM(c.changedAt)}` },
  ]
  return (
    <section>
      <h2 className="mb-2 text-[14px] font-bold text-ink">Lịch sử sửa điểm danh</h2>
      <Gate q={q}>
        {(list) => <DataTable caption="Lịch sử sửa điểm danh" columns={columns} rows={list} rowKey={(c) => `${c.userId}-${c.changedAt}-${c.newStatus}`} empty={<p className="font-semibold text-ink-secondary">Chưa có lần sửa nào.</p>} />}
      </Gate>
    </section>
  )
}
