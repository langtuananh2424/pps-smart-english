import { useQuery, useQueryClient } from '@tanstack/react-query'
import { api, postJson } from '../../lib/api'

export interface SupportInfo { inHours: boolean; etaMessage: string | null; zaloUrl: string | null; hotline: string | null }
export interface Ticket { id: number; subject: string; status: 'OPEN' | 'IN_PROGRESS' | 'CLOSED'; assigned: boolean; lastMessageAt: string; createdAt: string }
export interface TicketMessage { id: number; fromStaff: boolean; body: string; createdAt: string }
export interface TicketDetail { ticket: Ticket; messages: TicketMessage[] }

// Nhãn theo D-128: OPEN hiển thị "Mới".
export const STATUS_LABEL: Record<Ticket['status'], string> = { OPEN: 'Mới', IN_PROGRESS: 'Đang xử lý', CLOSED: 'Đã đóng' }
export const POLL_MS = 5000
const PAGE = 100 // khớp TicketMessenger.PAGE ở backend
export const formatTime = (iso: string) =>
  new Date(iso).toLocaleString('vi-VN', { hour: '2-digit', minute: '2-digit', day: '2-digit', month: '2-digit', year: 'numeric' })

export const useSupportInfo = () => useQuery({ queryKey: ['support', 'info'], queryFn: () => api<SupportInfo>('/support/info'), retry: false })
// D-128: khách chưa đăng nhập cũng cần Zalo/hotline nên dùng endpoint công khai.
export const useSupportContact = () =>
  useQuery({ queryKey: ['support', 'contact'], queryFn: () => api<SupportInfo>('/support/contact'), retry: 1, staleTime: 5 * 60_000 })
export const useMyTickets = () => useQuery({ queryKey: ['support', 'tickets'], queryFn: () => api<Ticket[]>('/support/tickets'), retry: false })

export const createTicket = (v: { subject: string; message: string }) => postJson<{ ticket: Ticket; info: SupportInfo }>('/support/tickets', v)
export const sendMessage = (id: number, body: string) => postJson<TicketMessage>(`/support/tickets/${id}/messages`, { body })
export const closeTicket = (id: number) => postJson<Ticket>(`/support/tickets/${id}/close`, {})

// Không có kênh realtime: hỏi lại mỗi 5 s chỉ lấy tin mới (after) rồi nối vào cache.
// react-query tự dừng khi tab ẩn (refetchIntervalInBackground tắt); ticket đóng thì dừng hẳn.
export function useTicketChat(id: number) {
  const qc = useQueryClient()
  const key = ['support', 'ticket', id]
  return useQuery({
    queryKey: key,
    retry: false,
    refetchInterval: (q) => (q.state.data?.ticket.status === 'CLOSED' ? false : POLL_MS),
    queryFn: async () => {
      const prev = qc.getQueryData<TicketDetail>(key)
      let messages = prev?.messages ?? []
      let ticket = prev?.ticket
      // Backend trả tối đa PAGE tin mỗi lần: đủ trang thì hỏi tiếp ngay, kể cả ticket đã đóng (không còn polling).
      for (;;) {
        const after = messages.at(-1)?.id
        const d = await api<TicketDetail>(`/support/tickets/${id}${after != null ? `?after=${after}` : ''}`)
        const seen = new Set(messages.map((m) => m.id))
        messages = [...messages, ...d.messages.filter((m) => !seen.has(m.id))]
        ticket = d.ticket
        if (d.messages.length < PAGE) return { ticket, messages }
      }
    },
  })
}
