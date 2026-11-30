import type { AttStatus, ScheduleItem } from './scheduleApi'

export const KIND_LABEL = { GROUP: 'Buổi nhóm', TUTORING: 'Kèm 1-1' } as const
export const ATT_LABEL: Record<AttStatus, string> = { PRESENT: 'Có mặt', ABSENT: 'Vắng', LATE: 'Đi muộn', EXCUSED: 'Vắng có phép' }
export const ATT_ORDER: AttStatus[] = ['PRESENT', 'ABSENT', 'LATE', 'EXCUSED']
export const DAY_LABEL = ['T2', 'T3', 'T4', 'T5', 'T6', 'T7', 'CN']

const pad = (n: number) => String(n).padStart(2, '0')
// Ngày địa phương dạng YYYY-MM-DD (toISOString sẽ lệch múi giờ).
export const ymd = (d: Date) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
export const parseYmd = (s: string) => new Date(`${s}T00:00:00`)
export const addDays = (d: Date, n: number) => {
  const r = new Date(d)
  r.setDate(r.getDate() + n)
  return r
}
// Tuần bắt đầu từ thứ Hai.
export const weekStart = (d: Date) => addDays(new Date(d.getFullYear(), d.getMonth(), d.getDate()), -((d.getDay() + 6) % 7))

export const fmtHM = (iso: string) => new Date(iso).toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit', hour12: false })
export const fmtRange = (a: string, b: string) => `${fmtHM(a)}–${fmtHM(b)}`
export const fmtDay = (iso: string) => new Date(iso).toLocaleDateString('vi-VN', { weekday: 'short', day: '2-digit', month: '2-digit' })
export const fmtDate = (iso: string) => new Date(iso).toLocaleDateString('vi-VN')
export const isCancelled = (s: Pick<ScheduleItem, 'status'>) => s.status === 'CANCELLED'
// Giờ địa phương của giá trị ISO, cho ô date/time khi sửa.
export const toDateInput = (iso: string) => ymd(new Date(iso))
export const toTimeInput = (iso: string) => `${pad(new Date(iso).getHours())}:${pad(new Date(iso).getMinutes())}`
