import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../lib/api'
import { useCursorList } from '../api'

export type TicketStatus = 'OPEN' | 'IN_PROGRESS' | 'CLOSED'
export interface TicketRow {
  id: number
  subject: string
  status: TicketStatus
  studentId: number
  studentEmail: string
  studentName: string | null
  assignedTo: number | null
  assigneeName: string | null
  lastMessageAt: string | null
  createdAt: string
}
export interface TicketMessage {
  id: number
  fromStaff: boolean
  body: string
  createdAt: string
}
export interface TicketThread {
  ticket: TicketRow
  messages: TicketMessage[]
}

export const POLL_MS = 5000
export const CLOSED_POLL_MS = 15_000 // ticket đóng: học viên có thể mở lại
const PAGE = 100 // số tin tối đa backend trả mỗi lần
const base = (id: string | number) => `/admin/support/tickets/${encodeURIComponent(String(id))}`

export type AssigneeFilter = '' | 'me' | 'none' | `${number}` // số = mã nhân viên
export interface AssigneeOption { id: number; name: string }
// Nhân viên đã từng nhận ticket, để chọn ở bộ lọc hộp thư. Lỗi thì bộ lọc chỉ còn "Của tôi" và "Chưa ai nhận".
export const useAssignees = () =>
  useQuery({ queryKey: ['admin', 'tickets', 'assignees'], queryFn: () => api<AssigneeOption[]>('/admin/support/assignees'), retry: false })
// FR-SUP-02, quyền ticket.manage. Giá trị rỗng = tất cả.
export const useTickets = (status: TicketStatus | '', assignee: AssigneeFilter = '') =>
  useCursorList<TicketRow>('tickets', '/admin/support/tickets', { status, assignee }, 20)

// FR-SUP-03, QT-STU-02: 20 ticket gần nhất của một học viên cho hồ sơ; cần ticket.manage.
export const useStudentTickets = (studentId: number, enabled: boolean) =>
  useQuery({
    queryKey: ['admin', 'tickets', 'student', studentId],
    queryFn: () => api<TicketRow[]>(`/admin/support/students/${studentId}/tickets`),
    enabled,
    retry: false,
  })

export interface SupportHour { dayOfWeek: number; open: string; close: string }
export interface SupportSettings { timezone: string; etaMessage: string | null; zaloUrl: string | null; hotline: string | null; hours: SupportHour[] }
const SETTINGS = '/admin/support/settings'
// D-128: xem với ticket.manage hoặc support.configure, sửa chỉ support.configure.
export const useSupportSettings = () => useQuery({ queryKey: ['admin', 'support-settings'], queryFn: () => api<SupportSettings>(SETTINGS), retry: false })
export function useSaveSupportSettings() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (v: SupportSettings) => api<SupportSettings>(SETTINGS, { method: 'PUT', body: JSON.stringify(v) }),
    onSuccess: (saved) => qc.setQueryData(['admin', 'support-settings'], saved),
  })
}

const merge = (a: TicketMessage[], b: TicketMessage[]) => {
  const seen = new Set(a.map((m) => m.id))
  return [...a, ...b.filter((m) => !seen.has(m.id))]
}

// Không có kênh realtime: hỏi lại mỗi POLL_MS, chỉ lấy tin mới (after = id tin cuối). Tab ẩn thì react-query tự dừng; ticket đóng thì hỏi chậm hơn.
export function useTicketThread(id: string) {
  const qc = useQueryClient()
  const key = ['admin', 'ticket', id]
  return useQuery({
    queryKey: key,
    retry: false,
    queryFn: async () => {
      const prev = qc.getQueryData<TicketThread>(key)
      let messages = prev?.messages ?? []
      let r: TicketThread
      // Đủ PAGE tin thì còn nữa: hỏi tiếp tới khi hết.
      do {
        const last = messages.at(-1)?.id
        r = await api<TicketThread>(`${base(id)}${last ? `?after=${last}` : ''}`)
        messages = merge(messages, r.messages)
      } while (r.messages.length >= PAGE)
      return { ticket: r.ticket, messages }
    },
    refetchInterval: (q) => (q.state.data?.ticket.status === 'CLOSED' ? CLOSED_POLL_MS : POLL_MS),
  })
}

// Nhận, trả lời, đóng: cập nhật luồng chat tại chỗ rồi làm mới hộp thư.
export function useTicketActions(id: string) {
  const qc = useQueryClient()
  const key = ['admin', 'ticket', id]
  const patch = (fn: (t: TicketThread) => TicketThread) => qc.setQueryData<TicketThread>(key, (t) => (t ? fn(t) : t))
  const done = () => qc.invalidateQueries({ queryKey: ['admin', 'tickets'] })
  const setTicket = (ticket: TicketRow) => {
    patch((t) => ({ ...t, ticket }))
    return done()
  }
  return {
    claim: useMutation({ mutationFn: () => api<TicketRow>(`${base(id)}/claim`, { method: 'POST' }), onSuccess: setTicket }),
    close: useMutation({ mutationFn: () => api<TicketRow>(`${base(id)}/close`, { method: 'POST' }), onSuccess: setTicket }),
    reply: useMutation({
      mutationFn: (body: string) => api<TicketMessage>(`${base(id)}/messages`, { method: 'POST', body: JSON.stringify({ body }) }),
      // Không nối tin vừa gửi vào cache: con trỏ after sẽ nhảy qua tin học viên gửi xen giữa. Hỏi lại từ con trỏ cũ.
      onSuccess: () => Promise.all([qc.invalidateQueries({ queryKey: key }), done()]),
    }),
  }
}

// FR-SUP-03: thao tác hỗ trợ, quyền student.support. Xong thì làm mới hồ sơ.
export function useSupportAction<V>(call: (v: V) => Promise<unknown>) {
  const qc = useQueryClient()
  return useMutation({ mutationFn: call, onSuccess: () => qc.invalidateQueries({ queryKey: ['admin', 'student'] }) })
}

const post = (path: string, body?: unknown) => api<unknown>(`/admin/support/${path}`, { method: 'POST', body: body === undefined ? undefined : JSON.stringify(body) })
export const supportWrites = {
  unlock: (id: number, reason: string) => post(`students/${id}/unlock`, { reason }),
  bonus: (id: number, amount: number, reason: string) => post(`students/${id}/bonus-quota`, { amount, reason }),
  resend: (id: number) => post(`students/${id}/resend-verification`),
  activate: (code: string, reason: string) => post(`orders/${encodeURIComponent(code)}/activate`, { reason }),
}
