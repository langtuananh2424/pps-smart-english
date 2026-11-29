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

// Mỗi học viên một nhóm radio 4 trạng thái và một ô ghi chú. Figma tc-att.
export function AttendanceList({ rows, marks, disabled, onChange }: { rows: { userId: number; displayName: string }[]; marks: Record<number, Mark>; disabled: boolean; onChange: (userId: number, m: Mark) => void }) {
  return (
    <ul className="flex flex-col gap-3">
      {rows.map((r) => {
        const m = marks[r.userId] ?? { status: null, note: '' }
        return (
          <li key={r.userId} className="flex flex-col gap-2">
            <fieldset className="grid gap-2 md:grid-cols-[160px_1fr] md:items-center">
              <legend className="sr-only">{r.displayName}</legend>
              <span className="font-extrabold text-ink" aria-hidden>{r.displayName}</span>
              <div className="grid grid-cols-2 gap-2 md:grid-cols-4">
                {ATT_ORDER.map((s) => (
                  <label key={s} className={`flex min-h-11 items-center gap-2 rounded-sm border px-3 text-sm font-bold text-ink ${m.status === s ? TONE[s] : 'border-line-brand bg-page'}`}>
                    <input type="radio" name={`att-${r.userId}`} aria-label={`${r.displayName}: ${ATT_LABEL[s]}`} checked={m.status === s} disabled={disabled} onChange={() => onChange(r.userId, { ...m, status: s })} className="size-4 accent-brand-strong" />
                    {ATT_LABEL[s]}
                  </label>
                ))}
              </div>
            </fieldset>
            <input
              aria-label={`Ghi chú cho ${r.displayName}`}
              value={m.note}
              maxLength={500}
              disabled={disabled}
              placeholder="Ghi chú (tùy chọn)"
              onChange={(e) => onChange(r.userId, { ...m, note: e.target.value })}
              className="min-h-11 w-full rounded-sm border border-line-input bg-input px-3 font-semibold text-ink md:ml-[168px] md:w-[calc(100%-168px)]"
            />
          </li>
        )
      })}
    </ul>
  )
}
