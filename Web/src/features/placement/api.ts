import { useQuery } from '@tanstack/react-query'
import { api, ApiError, postJson, sendKeepalive } from '../../lib/api'
import { DRAFT_SAVE_TIMEOUT_MS, toItems } from '../practice/api'
import type { Answers } from '../practice/types'
import type { Attempt, AttemptRef, Contact, LinkInfo, LinkStarted, ListenGrant, ListenState, MyPlacement, PlacementTest, SpeakingSet, StepPaper, Started, Submitted, Texts } from './types'

// Khách xác thực lượt bằng header này (token chỉ nhận một lần lúc bắt đầu); học viên dùng Bearer.
const withToken = (token?: string): RequestInit => ({ headers: token ? { 'X-Placement-Token': token } : {} })

export const startPlacement = (testId: number, contact: Contact, linkToken?: string) =>
  postJson<Started | LinkStarted>('/placement/attempts', { testId, ...contact, ...(linkToken ? { linkToken } : {}) })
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
    signal: AbortSignal.timeout(DRAFT_SAVE_TIMEOUT_MS),
  })

export const submitPlacement = (id: number, answers: Answers, token?: string) =>
  api<Submitted>(`/placement/attempts/${id}/submit`, {
    ...withToken(token),
    method: 'POST',
    body: JSON.stringify({ answers: toItems(answers) }),
  })

// Lỗi mạng (fetch ném TypeError) khác lỗi do server trả: chỉ lỗi mạng mới chờ có mạng rồi gửi lại.
export const isNetworkError = (e: unknown) => !(e instanceof ApiError)

// Lượt làm bằng link (D-262, D-263). Mã link và mã dự thi đi trong body, không nằm trong đường dẫn.
export const resolveLink = (token: string) => postJson<LinkInfo>('/placement/links/resolve', { token })
export const resumeByCode = (phone: string, code: string) => postJson<Required<AttemptRef>>('/placement/resume', { phone, code })
export const fetchMyLive = () => api<{ attemptId: number | null }>('/placement/my-live')

const post = <T,>(path: string, token?: string, body?: string) => api<T>(`/placement/attempts/${path}`, { ...withToken(token), method: 'POST', body })
export const writingItems = (texts: Texts) => Object.entries(texts).map(([id, text]) => ({ questionId: Number(id), text }))
export const startStep = (id: number, skill: string, token?: string) => post<StepPaper>(`${id}/steps/${skill}/start`, token)
export const saveStep = (id: number, skill: string, answers: unknown[], token?: string) =>
  api<{ remainingSec: number }>(`/placement/attempts/${id}/steps/${skill}/draft`, { ...withToken(token), method: 'PUT', body: JSON.stringify({ answers }), signal: AbortSignal.timeout(DRAFT_SAVE_TIMEOUT_MS) })
export const submitStep = (id: number, skill: string, answers: unknown[], token?: string) =>
  post<Attempt>(`${id}/steps/${skill}/submit`, token, JSON.stringify({ answers }))
export const fetchSpeaking = (id: number, token?: string) => api<SpeakingSet>(`/placement/attempts/${id}/speaking`, withToken(token))
export const finishSpeaking = (id: number, token?: string) => post<Attempt>(`${id}/speaking/finish`, token)
export const deferSpeaking = (id: number, token?: string) => post<Attempt>(`${id}/speaking/defer`, token)

// Nghe theo số lần của ca thi (D-265).
const listenPath = (a: AttemptRef, groupId: number) => `/placement/attempts/${a.attemptId}/listening/${groupId}`
const progress = (a: AttemptRef, positionMs: number, ended: boolean): RequestInit => ({ ...withToken(a.guestToken), method: 'PUT', body: JSON.stringify({ positionMs, ended }) })
export const fetchListen = (a: AttemptRef, groupId: number) => api<ListenState>(listenPath(a, groupId), withToken(a.guestToken))
export const playListen = (a: AttemptRef, groupId: number) => api<ListenGrant>(`${listenPath(a, groupId)}/play`, { ...withToken(a.guestToken), method: 'POST' })
export const reportListen = (a: AttemptRef, groupId: number, positionMs: number, ended: boolean) =>
  api<ListenState>(`${listenPath(a, groupId)}/progress`, progress(a, positionMs, ended))
export const reportListenOnExit = (a: AttemptRef, groupId: number, positionMs: number) =>
  void sendKeepalive(`${listenPath(a, groupId)}/progress`, progress(a, positionMs, false)).catch(() => {})
