import { useState } from 'react'
import { Button, IconButton, staffIcon } from '../../components/staff'
import { MODE_LABEL } from './format'
import { useSchedule, type ScheduleItem } from './scheduleApi'
import { addDays, DAY_LABEL, fmtDay, fmtRange, isCancelled, KIND_LABEL, parseYmd, weekStart, ymd } from './scheduleFormat'
import { SessionActions } from './SessionActions'
import { Gate } from './ui'

const safeUrl = (u: string | null) => (u && /^https?:\/\//i.test(u) ? u : null)
const dm = (d: Date) => d.toLocaleDateString('vi-VN', { day: '2-digit', month: '2-digit' })

// Ô buổi học: viền trái brand cho buổi nhóm, nền trung tính cho kèm 1-1 và buổi đã hủy.
function Chip({ i }: { i: ScheduleItem }) {
  const cancelled = isCancelled(i)
  const url = i.mode === 'ONLINE' && !cancelled ? safeUrl(i.meetingUrl) : null
  const tone = i.kind === 'GROUP' && !cancelled ? 'border-l-[3px] border-brand bg-subtle' : 'bg-muted'
  return (
    <li className={`flex flex-col gap-1 rounded-[8px] p-2 text-[13px] ${tone}`}>
      <span className={`font-bold ${cancelled ? 'text-ink-secondary line-through' : 'text-ink'}`}>{fmtRange(i.startsAt, i.endsAt)}</span>
      <span className="font-semibold text-ink">{i.className}</span>
      <span className="text-xs text-ink-secondary">
        {KIND_LABEL[i.kind]} · {MODE_LABEL[i.mode]}
        {i.taughtByName ? ` · ${i.taughtByName}` : ''}
      </span>
      {(cancelled || i.changed || i.marked) && (
        <span className="flex flex-wrap gap-x-2 text-xs font-bold text-ink-secondary">
          {cancelled && <span className="text-danger-fg">Đã hủy</span>}
          {i.changed && !cancelled && <span>Đã đổi</span>}
          {i.marked && <span>Đã điểm danh</span>}
        </span>
      )}
      {i.changed && i.previousStartsAt && i.previousEndsAt && (
        <span className="text-xs text-ink-secondary">Giờ cũ: {fmtDay(i.previousStartsAt)} · {fmtRange(i.previousStartsAt, i.previousEndsAt)}</span>
      )}
      {i.note && <span className="text-xs text-ink-secondary">Ghi chú: {i.note}</span>}
      <div className="mt-1 flex flex-wrap gap-1.5">
        {url && (
          <a href={url} target="_blank" rel="noopener noreferrer" aria-label={`Vào lớp ${i.className}`} className="inline-flex min-h-11 items-center text-xs font-bold text-brand-strong underline md:min-h-8">
            Vào lớp
          </a>
        )}
        <SessionActions i={i} />
      </div>
    </li>
  )
}

// Lịch tuần của giáo viên (GET /me/schedule): lưới 7 cột từ lg, xếp dọc từng ngày ở mobile; lọc lớp phía client.
export function StaffWeek({ classId, initialDay }: { classId?: number; initialDay?: string }) {
  const [start, setStart] = useState(() => weekStart(initialDay ? parseYmd(initialDay) : new Date()))
  const q = useSchedule(ymd(start), ymd(addDays(start, 6)))
  const today = ymd(new Date())
  return (
    <section className="flex flex-col gap-3">
      <div className="flex flex-wrap items-center gap-2">
        <IconButton aria-label="Tuần trước" icon={staffIcon.chevronLeft} onClick={() => setStart(addDays(start, -7))} />
        <IconButton aria-label="Tuần sau" icon={staffIcon.chevronRight} onClick={() => setStart(addDays(start, 7))} />
        <h2 className="text-[14px] font-bold text-ink">{dm(start)} – {dm(addDays(start, 6))}</h2>
        <Button variant="ghost" onClick={() => setStart(weekStart(new Date()))}>Hôm nay</Button>
      </div>
      <Gate q={q}>
        {(all) => {
          const list = all.filter((i) => !classId || i.classId === classId)
          return (
            <>
            {list.length === 0 && <p className="font-semibold text-ink-secondary lg:hidden">Không có buổi học trong tuần này.</p>}
            <div className="grid grid-cols-1 overflow-hidden rounded-[12px] border border-line bg-surface lg:grid-cols-7 lg:divide-x lg:divide-line">
              {DAY_LABEL.map((label, n) => {
                const d = addDays(start, n)
                const key = ymd(d)
                const items = list.filter((i) => ymd(new Date(i.startsAt)) === key)
                return (
                  <div key={key} className={`min-w-0 flex-col border-t border-line first:border-t-0 lg:border-t-0 ${items.length === 0 ? 'hidden lg:flex' : 'flex'}`}>
                    <h3 className={`h-[34px] px-3 text-xs font-bold leading-[34px] ${key === today ? 'bg-subtle text-brand-strong' : 'bg-muted text-ink-secondary'}`}>
                      {label} · {dm(d)}
                    </h3>
                    <ul className="flex flex-col gap-2 p-2 lg:min-h-40">{items.map((i) => <Chip key={i.id} i={i} />)}</ul>
                  </div>
                )
              })}
            </div>
            </>
          )
        }}
      </Gate>
    </section>
  )
}
