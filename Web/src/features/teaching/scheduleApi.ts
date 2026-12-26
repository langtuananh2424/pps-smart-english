import { useQuery } from '@tanstack/react-query'
import { api, postJson } from '../../lib/api'
import { useTeachWrite } from './api'
import { addDays, parseYmd, ymd } from './scheduleFormat'

// Khớp SessionDtos, ScheduleItem, attendance của backend (FR-SES-01..04, D-180).
export type AttStatus = 'PRESENT' | 'ABSENT' | 'LATE' | 'EXCUSED'
export interface Session {
  id: number
  classId: number
  kind: 'GROUP' | 'TUTORING'
  studentId: number | null
  mode: 'ONLINE' | 'OFFLINE'
  startsAt: string
  endsAt: string
  meetingUrl: string | null
  taughtBy: number | null
  taughtByName: string | null
  status: string // SCHEDULED | CANCELLED
  marked: boolean
  myStatus: AttStatus | null
  note: string | null
  changed: boolean
  previousStartsAt: string | null
  previousEndsAt: string | null
}
export interface ScheduleItem extends Session {
  className: string
  courseTitle: string
}
export interface AttendanceRow {
  userId: number
  displayName: string
  status: AttStatus | null
  markedBy: number | null
  markedByName?: string | null
  markedAt: string | null
  note?: string | null
}
export interface AttendanceChange {
  userId: number
  oldStatus: AttStatus
  newStatus: AttStatus
  oldNote: string | null
  newNote: string | null
  changedBy: number
  changedByName: string | null
  changedAt: string
}
export interface MyAttendance {
  present: number
  late: number
  absent: number
  excused: number
  marked: number
  ratePercent: number | null
}
export interface WaitingCourse {
  courseId: number
  courseTitle: string
  purchasedAt: string
}
export interface MyClass {
  id: number
  courseId: number
  courseTitle: string
  name: string
  startsOn: string
  endsOn: string
  mode: 'ONLINE' | 'OFFLINE'
  status: string
  teacher: { userId: number; displayName: string } | null
}
export interface SessionBody {
  startsAt?: string
  endsAt?: string
  mode?: string
  meetingUrl?: string
  note?: string
  taughtBy?: number
  repeatUntil?: string
}
export interface MarkBody {
  userId: number
  status: AttStatus
  note?: string
}

const KEY = 'teaching'
const sess = (classId: number, id?: number) => `/classes/${classId}/sessions${id ? `/${id}` : ''}`

export const useSchedule = (from: string, to: string) =>
  useQuery({ queryKey: [KEY, 'schedule', from, to], queryFn: () => api<ScheduleItem[]>(`/me/schedule?from=${from}&to=${to}`) })
// day (YYYY-MM-DD): lấy quanh ngày của buổi; không có thì máy chủ trả khoảng mặc định (hôm nay -7 đến +60 ngày).
export const useClassSessions = (classId: number, enabled = true, day?: string | null) => {
  const q = day && /^\d{4}-\d{2}-\d{2}$/.test(day) ? `?from=${ymd(addDays(parseYmd(day), -1))}&to=${ymd(addDays(parseYmd(day), 1))}` : ''
  return useQuery({ queryKey: [KEY, 'sessions', classId, q], queryFn: () => api<Session[]>(sess(classId) + q), enabled: enabled && classId > 0 })
}
export const useAttendance = (classId: number, id: number) =>
  useQuery({ queryKey: [KEY, 'attendance', classId, id], queryFn: () => api<AttendanceRow[]>(`${sess(classId, id)}/attendance`) })
export const useAttendanceHistory = (classId: number, id: number, enabled: boolean) =>
  useQuery({ queryKey: [KEY, 'att-history', classId, id], queryFn: () => api<AttendanceChange[]>(`${sess(classId, id)}/attendance/history`), enabled })
export const useMyAttendance = (classId: number) =>
  useQuery({ queryKey: [KEY, 'my-attendance', classId], queryFn: () => api<MyAttendance>(`/classes/${classId}/attendance/me`) })
export const useWaitingCourses = (enabled = true) => useQuery({ queryKey: [KEY, 'waiting'], queryFn: () => api<WaitingCourse[]>('/me/classes/waiting'), enabled })
export const useMyClasses = (enabled = true) => useQuery({ queryKey: [KEY, 'my-classes'], queryFn: () => api<MyClass[]>('/me/classes'), enabled })

export const useCreateSession = () =>
  useTeachWrite((v: { classId: number; body: SessionBody }) => postJson<Session[]>(sess(v.classId), v.body))
export const usePatchSession = () =>
  useTeachWrite((v: { classId: number; id: number; body: SessionBody }) =>
    api<Session>(sess(v.classId, v.id), { method: 'PATCH', body: JSON.stringify(v.body) }),
  )
export const useCancelSession = () =>
  useTeachWrite((v: { classId: number; id: number }) => postJson<Session>(`${sess(v.classId, v.id)}/cancel`, {}))
export const useMarkAttendance = (classId: number, id: number) =>
  useTeachWrite((marks: MarkBody[]) =>
    api<AttendanceRow[]>(`${sess(classId, id)}/attendance`, { method: 'PUT', body: JSON.stringify({ marks }) }),
  )
