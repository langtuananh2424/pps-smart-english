import { useState, type ReactNode } from 'react'
import { Section, btnOutline } from '../admin/ui'
import { MODE_LABEL } from './format'
import { useSchedule, type ScheduleItem } from './scheduleApi'
import { addDays, ATT_LABEL, DAY_LABEL, fmtDay, fmtRange, isCancelled, KIND_LABEL, parseYmd, weekStart, ymd } from './scheduleFormat'
import { Gate, Pill } from './ui'

const safeUrl = (u: string | null) => (u && /^https?:\/\//i.test(u) ? u : null)

export function ScheduleRow({ i, student, actions }: { i: ScheduleItem; student?: boolean; actions?: ReactNode }) {
  const cancelled = isCancelled(i)
  const url = i.mode === 'ONLINE' && !cancelled ? safeUrl(i.meetingUrl) : null
  const status = student ? (i.myStatus ? ATT_LABEL[i.myStatus] : new Date(i.startsAt).getTime() > Date.now() ? 'Sắp diễn ra' : 'Theo lịch') : null
  return (
    <li className={`flex flex-col gap-2 rounded-md border border-line-brand p-3 ${cancelled ? 'bg-muted' : 'bg-surface'}`}>
      <div className="flex flex-wrap items-center gap-2">
        <span className={`font-black ${cancelled ? 'text-ink-secondary line-through' : 'text-ink'}`}>{fmtDay(i.startsAt)} · {fmtRange(i.startsAt, i.endsAt)}</span>
        {cancelled && <Pill danger>Đã hủy</Pill>}
        {i.changed && !cancelled && <Pill>Đã đổi</Pill>}
        {i.marked && !student && <Pill>Đã điểm danh</Pill>}
      </div>
      <p className="font-extrabold text-ink">
        {KIND_LABEL[i.kind]} · {i.className}
      </p>
      <p className="font-semibold text-ink-secondary">
        {MODE_LABEL[i.mode]}
        {i.taughtByName ? ` · ${i.taughtByName}` : ''}
        {status ? ` · ${status}` : ''}
      </p>
      {i.changed && i.previousStartsAt && i.previousEndsAt && (
        <p className="text-sm font-semibold text-ink-secondary">Giờ cũ: {fmtDay(i.previousStartsAt)} · {fmtRange(i.previousStartsAt, i.previousEndsAt)}</p>
      )}
      {i.note && <p className="text-sm font-semibold text-ink-secondary">Ghi chú: {i.note}</p>}
      {(url || actions) && (
        <div className="flex flex-wrap gap-2">
          {url && (
            <a href={url} target="_blank" rel="noopener noreferrer" aria-label={`Vào lớp ${i.className}`} className={btnOutline}>
              Vào lớp
            </a>
          )}
          {actions}
        </div>
      )}
    </li>
  )
}

const chip = (on: boolean) =>
  `min-h-11 flex-1 rounded-sm px-2 text-sm font-extrabold ${on ? 'bg-subtle text-brand-strong' : 'bg-page text-ink-secondary'}`

// Lịch gộp theo tuần (GET /me/schedule): chọn ngày trong tuần hoặc xem cả tuần; lọc lớp ở phía client.
export function WeekSchedule({ classId, initialDay, student, actions }: { classId?: number; initialDay?: string; student?: boolean; actions?: (i: ScheduleItem) => ReactNode }) {
  const today = ymd(new Date())
  const [start, setStart] = useState(() => weekStart(initialDay ? parseYmd(initialDay) : new Date()))
  const [day, setDay] = useState<string | null>(initialDay ?? today)
  const q = useSchedule(ymd(start), ymd(addDays(start, 6)))
  const days = DAY_LABEL.map((l, n) => ({ label: l, key: ymd(addDays(start, n)), num: addDays(start, n).getDate() }))
  const go = (s: Date, d: string | null) => (setStart(s), setDay(d))
  return (
    <>
      <Section title={`Tuần ${addDays(start, 0).toLocaleDateString('vi-VN', { day: '2-digit', month: '2-digit' })} – ${addDays(start, 6).toLocaleDateString('vi-VN', { day: '2-digit', month: '2-digit' })}`}>
        <div className="flex flex-wrap gap-2 max-sm:[&>button]:flex-1 max-sm:[&>button]:whitespace-nowrap max-sm:[&>button]:px-1">
          <button type="button" className={btnOutline} onClick={() => go(addDays(start, -7), null)}>Tuần trước</button>
          <button type="button" className={btnOutline} onClick={() => go(weekStart(new Date()), today)}>Hôm nay</button>
          <button type="button" className={btnOutline} onClick={() => go(addDays(start, 7), null)}>Tuần sau</button>
        </div>
        <div className="grid grid-cols-4 gap-1.5 sm:flex sm:gap-1" role="group" aria-label="Ngày trong tuần">
          {days.map((d) => (
            <button key={d.key} type="button" aria-pressed={day === d.key} aria-label={`${d.label} ngày ${d.num}`} onClick={() => setDay(d.key)} className={chip(day === d.key)}>
              {d.label}
              <span className="block text-xs">{d.num}</span>
            </button>
          ))}
          <button type="button" aria-pressed={day === null} onClick={() => setDay(null)} className={chip(day === null)}>Cả tuần</button>
        </div>
      </Section>
      <Section title="Các buổi">
        <Gate q={q}>
          {(all) => {
            const list = all.filter((i) => (!classId || i.classId === classId) && (!day || ymd(new Date(i.startsAt)) === day))
            return list.length === 0 ? (
              <p className="font-semibold text-ink-secondary">Không có buổi học {day ? 'trong ngày này' : 'trong tuần này'}.</p>
            ) : (
              <ul className="flex flex-col gap-3">
                {list.map((i) => (
                  <ScheduleRow key={i.id} i={i} student={student} actions={actions?.(i)} />
                ))}
              </ul>
            )
          }}
        </Gate>
      </Section>
    </>
  )
}
