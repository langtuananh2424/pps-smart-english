import { useQuery } from '@tanstack/react-query'
import { api, ApiError, postJson } from '../../lib/api'
import { toItems } from '../practice/api'
import type { Answers } from '../practice/types'
import type { Attempt, AttemptRef, Contact, ExamSlot, LinkInfo, MyPlacement, PlacementTest, SpeakingSet, Started, Submitted, Texts, WritingStart } from './types'

// Khách xác thực lượt bằng header này (token chỉ nhận một lần lúc bắt đầu); học viên dùng Bearer.
const withToken = (token?: string): RequestInit => ({ headers: token ? { 'X-Placement-Token': token } : {} })

export const startPlacement = (testId: number, contact: Contact, linkToken?: string) =>
  postJson<Started>('/placement/attempts', { testId, ...contact, ...(linkToken ? { linkToken } : {}) })
export const fetchAttempt = (id: number, token?: string) => api<Attempt>(`/placement/attempts/${id}`, withToken(token))
// Nạp một lần mỗi phiên trang: khách bị giới hạn số lần xem theo IP.
export const usePlacementTests = (enabled: boolean) =>
  useQuery({
    queryKey: ['placement', 'tests'],
    queryFn: ({ signal }) => api<PlacementTest[]>('/placement/tests', { signal }),
    enabled,
    staleTime: Infinity,
    refetchOnWindowFocus: false,
    retry: false,
  })
export const fetchMine = () => api<MyPlacement>('/me/placement')
export const useMyPlacement = (enabled: boolean) => useQuery({ queryKey: ['me', 'placement'], queryFn: fetchMine, enabled, retry: false })

export const saveDraft = (id: number, answers: Answers, token?: string) =>
  api<{ remainingSec: number }>(`/placement/attempts/${id}/draft`, {
    ...withToken(token),
    method: 'PUT',
    body: JSON.stringify({ answers: toItems(answers) }),
  })

export const submitPlacement = (id: number, answers: Answers, token?: string) =>
  api<Submitted>(`/placement/attempts/${id}/submit`, {
    ...withToken(token),
    method: 'POST',
    body: JSON.stringify({ answers: toItems(answers) }),
  })

// Lỗi mạng (fetch ném TypeError) khác lỗi do server trả: chỉ lỗi mạng mới chờ có mạng rồi gửi lại.
export const isNetworkError = (e: unknown) => !(e instanceof ApiError)

// Đợt 2: link làm bài, Viết, ca thi Nói. Mã link và mã dự thi đi trong body, không nằm trong đường dẫn.
export const resolveLink = (token: string) => postJson<LinkInfo>('/placement/links/resolve', { token })
export const resumeByCode = (phone: string, code: string) => postJson<Required<AttemptRef>>('/placement/resume', { phone, code })
export const fetchMyLive = () => api<{ attemptId: number | null }>('/placement/my-live')
export const fetchSlots = (id: number, token?: string) => api<ExamSlot[]>(`/placement/attempts/${id}/sessions`, withToken(token))
export const chooseSlot = (id: number, sessionId: number, token?: string) =>
  api<unknown>(`/placement/attempts/${id}/session`, { ...withToken(token), method: 'PUT', body: JSON.stringify({ sessionId }) })

const writingBody = (texts: Texts) => JSON.stringify({ answers: Object.entries(texts).map(([id, text]) => ({ questionId: Number(id), text })) })
export const startWriting = (id: number, token?: string) => api<WritingStart>(`/placement/attempts/${id}/writing/start`, { ...withToken(token), method: 'POST' })
export const saveWriting = (id: number, texts: Texts, token?: string) =>
  api<{ remainingSec: number }>(`/placement/attempts/${id}/writing/draft`, { ...withToken(token), method: 'PUT', body: writingBody(texts) })
export const submitWritingPart = (id: number, texts: Texts, token?: string) =>
  api<unknown>(`/placement/attempts/${id}/writing/submit`, { ...withToken(token), method: 'POST', body: writingBody(texts) })
export const fetchSpeaking = (id: number, token?: string) => api<SpeakingSet>(`/placement/attempts/${id}/speaking`, withToken(token))
// D-263: xin thi Nói ngay, chờ giáo viên duyệt.
const speakingRequest = (method: 'POST' | 'DELETE') => (id: number, token?: string) =>
  api<unknown>(`/placement/attempts/${id}/speaking/request`, { ...withToken(token), method })
export const requestSpeaking = speakingRequest('POST')
export const cancelSpeakingRequest = speakingRequest('DELETE')
