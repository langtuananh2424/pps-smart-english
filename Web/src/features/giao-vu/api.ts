import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, postJson } from '../../lib/api'
import { useCursorList, usePagedList } from '../admin/api'

// Hợp đồng đợt #59/#60 (D-180); phần cũ khớp ClassDtos của backend.
export interface Course {
  id: number
  title: string
  slug: string
  status: string
}
export interface Candidate {
  userId: number
  displayName: string
  email: string
}
export interface WaitingRow {
  enrollmentId: number
  userId: number
  displayName: string
  email: string
  courseId: number
  courseTitle: string
  purchasedAt: string
  completedClassName?: string | null // D-246: lớp đã học xong gần nhất trong khóa
}
export interface WeeklySlot {
  dayOfWeek: number // ISO 1 (thứ hai) đến 7 (chủ nhật), giờ Việt Nam
  start: string // HH:mm
  end: string
}
export interface BulkRejection {
  userId: number
  name: string | null
  reason: string
  message: string
}
// details của 409 bulk_rejected (D-243).
export interface BulkRejectedDetails {
  seatsLeft: number
  requested: number
  rejected: BulkRejection[]
}
export interface ClassRow {
  id: number
  courseId: number
  courseTitle: string
  name: string
  startsOn: string
  endsOn: string
  mode: 'ONLINE' | 'OFFLINE'
  capacity: number
  status: string
  activeMembers: number
  teacher: { userId: number; displayName: string } | null
  weeklySlots?: WeeklySlot[] // D-244: chỉ danh sách lớp của giáo vụ
}
export interface StaffRow {
  id: number
  userId: number
  displayName: string
  role: 'TEACHER' | 'ASSISTANT'
  assignedFrom: string
  assignedTo: string | null
  active: boolean
}
export interface MemberRow {
  userId: number
  displayName: string
  email: string
  status: string
}
export interface Detail {
  info: ClassRow
  staff: StaffRow[]
  members: MemberRow[] | null
}
export interface HistoryRow {
  classId: number
  className: string
  status: string
  joinedAt: string
  leftAt: string | null
  joinedByName?: string | null // B7: người xếp/chuyển vào
  leftByName?: string | null // người chuyển đi/rút; null nếu còn học, đóng lớp hoặc bản ghi cũ
}
export interface ScheduleItem {
  id: number
  classId: number
  className: string
  courseTitle: string
  kind: 'GROUP' | 'TUTORING'
  mode: 'ONLINE' | 'OFFLINE'
  startsAt: string
  endsAt: string
  meetingUrl: string | null
  taughtBy?: number | null
  taughtByName: string | null
  status: string
  marked: boolean
  note?: string | null
  changed?: boolean
  previousStartsAt?: string | null
  previousEndsAt?: string | null
}
export interface Thresholds {
  overdueAssignments: number
  absences: number
  unitsBehind: number
  minAvgPercent: number
}
export interface ReminderSettings {
  reminderMinutes: number
  assignmentReminderHours: number
  allowReassignCompleted?: boolean // D-246
}
export interface ClassBody {
  courseId?: number
  name: string
  startsOn: string
  endsOn: string
  mode: string
  capacity: number
}
export interface StaffBody {
  userId: number
  from?: string
  to?: string
}
export interface TutoringBody {
  studentId: number
  assistantId: number
  startsAt: string
  endsAt: string
  mode: string
  meetingUrl?: string
  note?: string
}

const A = '/admin/classes'
const qs = (p: Record<string, string>) => new URLSearchParams(Object.entries(p).filter(([, v]) => v)).toString()

export const useCourses = () => useQuery({ queryKey: ['admin', 'gv-courses'], queryFn: () => api<Course[]>(`${A}/courses`) })
export const useCandidates = (role: 'TEACHER' | 'ASSISTANT', enabled = true) =>
  useQuery({ queryKey: ['admin', 'gv-staff-candidates', role], queryFn: () => api<Candidate[]>(`${A}/staff-candidates?role=${role}`), enabled })
export const useWaiting = (p: { q: string; courseId: string }, page: number) => usePagedList<WaitingRow>('gv-waiting', `${A}/waiting`, p, page)
export interface TeacherRow {
  userId: number
  displayName: string
  username: string
  roles: ('TEACHER' | 'ASSISTANT')[]
  classes: { classId: number; name: string; role: 'TEACHER' | 'ASSISTANT' }[]
  sessionsThisWeek: number
  weeklySlots: WeeklySlot[]
}
// FR-CLS-09 (D-245): người dạy đang hoạt động, ít buổi tuần này nhất trước.
export const useTeacherRoster = (p: { q: string; role: string }, page: number) => usePagedList<TeacherRow>('gv-teachers', `${A}/teachers`, p, page)
export const useClassList = (p: { q: string; status: string; courseId: string }, page: number) => usePagedList<ClassRow>('gv-classes', A, p, page)
// Một trang 100 lớp mở của khóa đủ cho màn chọn lớp.
// Lớp đã đóng cùng khóa, chỉ để hiện "Lớp không thể chọn" (tối đa 20).
export const useClosedClasses = (courseId: string) => useCursorList<ClassRow>('gv-closed', A, { status: 'CLOSED', courseId }, 20)
export const useOpenClasses = (courseId: string) => useCursorList<ClassRow>('gv-open', A, { status: 'OPEN', courseId }, 100)
export const useDetail = (id: number) => useQuery({ queryKey: ['admin', 'gv-class', id], queryFn: () => api<Detail>(`/classes/${id}`) })
export const useHistory = (userId: number) =>
  useQuery({ queryKey: ['admin', 'gv-history', userId], queryFn: () => api<HistoryRow[]>(`${A}/students/${userId}/history`) })
export const useSchedule = (p: Record<string, string>) =>
  useQuery({ queryKey: ['admin', 'gv-schedule', p], queryFn: () => api<ScheduleItem[]>(`${A}/schedule?${qs(p)}`) })
export const useThresholds = (courseId: number) =>
  useQuery({ queryKey: ['admin', 'gv-lag', courseId], queryFn: () => api<Thresholds>(`${A}/courses/${courseId}/lag-thresholds`), enabled: courseId > 0 })

// Ghi xong làm mới mọi dữ liệu quản trị lớp và khu giảng dạy.
function useWrite<V, R = unknown>(call: (v: V) => Promise<R>) {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: call,
    onSuccess: () => Promise.all([qc.invalidateQueries({ queryKey: ['admin'] }), qc.invalidateQueries({ queryKey: ['teaching'] })]),
  })
}
const put = <T,>(path: string, body: unknown) => api<T>(path, { method: 'PUT', body: JSON.stringify(body) })
const del = <T,>(path: string) => api<T>(path, { method: 'DELETE' })

// Có fromClassId thì chuyển lớp, không thì xếp lớp lần đầu.
export const useMoveMember = () =>
  useWrite(({ userId, toClassId, fromClassId }: { userId: number; toClassId: number; fromClassId?: number }) =>
    fromClassId ? postJson(`${A}/${fromClassId}/members/${userId}/transfer`, { toClassId }) : postJson(`${A}/${toClassId}/members`, { userId }),
  )
// D-243: xếp nhiều học viên một lần, toàn bộ hoặc không.
export const useBulkAssign = () =>
  useWrite(({ classId, userIds }: { classId: number; userIds: number[] }) => postJson(`${A}/${classId}/members/bulk`, { userIds }))
export const useWithdraw = (classId: number) => useWrite((userId: number) => del(`${A}/${classId}/members/${userId}`))
export const useCreateClass = () => useWrite((b: ClassBody) => postJson<ClassRow>(A, b))
export const usePatchClass = (id: number) => useWrite((b: ClassBody) => api<ClassRow>(`${A}/${id}`, { method: 'PATCH', body: JSON.stringify(b) }))
export const useCloseClass = (id: number) => useWrite(() => postJson(`${A}/${id}/close`, {}))
export const useSetTeacher = (id: number) => useWrite((b: StaffBody) => put(`${A}/${id}/teacher`, b))
export const useAddAssistant = (id: number) => useWrite((b: StaffBody) => postJson(`${A}/${id}/assistants`, b))
export const useRevokeStaff = (id: number) => useWrite((assignmentId: number) => del(`${A}/${id}/staff/${assignmentId}`))
export const useTutoring = (id: number) => useWrite((b: TutoringBody) => postJson(`${A}/${id}/tutoring`, b))
export const useReminderSettings = () => useQuery({ queryKey: ['admin', 'gv-settings'], queryFn: () => api<ReminderSettings>(`${A}/settings`) })
export const useSaveReminderSettings = () => useWrite((b: ReminderSettings) => put<ReminderSettings>(`${A}/settings`, b))
export const useSaveThresholds = (courseId: number) => useWrite((b: Thresholds) => put<Thresholds>(`${A}/courses/${courseId}/lag-thresholds`, b))
