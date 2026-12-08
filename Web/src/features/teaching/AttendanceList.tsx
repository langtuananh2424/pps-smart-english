import { DataTable, type Column } from '../../components/staff'
import { ATT_LABEL, ATT_ORDER } from './scheduleFormat'
import type { AttStatus } from './scheduleApi'

export interface Mark {
  status: AttStatus | null
  note: string
}
const TONE: Record<AttStatus, string> = {
  PRESENT: 'border-success bg-success-bg',
  LATE: 'border-reward-star bg-reward-bg',
  ABSENT: 'border-danger bg-danger-bg',
  EXCUSED: 'border-line bg-muted',
}
type Row = { userId: number; displayName: string }

// Mỗi học viên một dòng: nhóm radio 4 trạng thái và một ô ghi chú.
export function AttendanceList({ rows, marks, disabled, onChange }: { rows: Row[]; marks: Record<number, Mark>; disabled: boolean; onChange: (userId: number, m: Mark) => void }) {
  const mark = (r: Row): Mark => marks[r.userId] ?? { status: null, note: '' }
  const columns: Column<Row>[] = [
    { key: 'name', header: 'Học viên', width: 'w-48', render: (r) => <span className="font-bold text-ink">{r.displayName}</span> },
    {
      key: 'status',
      header: 'Trạng thái',
      render: (r) => (
        <fieldset className="flex flex-wrap gap-1.5">
          <legend className="sr-only">{r.displayName}</legend>
          {ATT_ORDER.map((s) => (
            <label key={s} className={`flex min-h-11 items-center gap-1.5 rounded-[8px] border px-2.5 text-xs font-bold text-ink md:min-h-8 ${mark(r).status === s ? TONE[s] : 'border-line bg-surface'}`}>
              <input type="radio" name={`att-${r.userId}`} aria-label={`${r.displayName}: ${ATT_LABEL[s]}`} checked={mark(r).status === s} disabled={disabled} onChange={() => onChange(r.userId, { ...mark(r), status: s })} className="size-4 accent-brand-strong" />
              {ATT_LABEL[s]}
            </label>
          ))}
        </fieldset>
      ),
    },
    {
      key: 'note',
      header: 'Ghi chú',
      width: 'w-64',
      render: (r) => (
        <input
          aria-label={`Ghi chú cho ${r.displayName}`}
          value={mark(r).note}
          maxLength={500}
          disabled={disabled}
          placeholder="Tùy chọn"
          onChange={(e) => onChange(r.userId, { ...mark(r), note: e.target.value })}
          className="min-h-11 w-full rounded-[8px] border border-line-input bg-surface px-3 text-[13px] text-ink placeholder:text-ink-muted focus-visible:outline-2 focus-visible:outline-brand md:min-h-8"
        />
      ),
    },
  ]
  return <DataTable caption="Điểm danh" columns={columns} rows={rows} rowKey={(r) => r.userId} twoLine />
}
