import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../lib/api'
import type { PlacementKind, PlacementResult } from '../../placement/types'
import type { BankGroup, QuestionMedia } from '../../practice/types'
import { usePagedList, type Page } from '../api'

// FR-ADM-06 (D-262): API nhân viên của kiểm tra đầu vào (đặc tả mục 15.4).
export type AttemptState = 'IN_PROGRESS' | 'NEED_WRITING' | 'NEED_SESSION' | 'BOOKED' | 'WRITING' | 'GRADING' | 'SPEAKING' | 'ABSENT' | 'DONE'
export type ManualSkills = Partial<Record<string, { band: number | null; comment: string | null }>>
export interface SessionTime {
  id: number
  startsAt: string
  entryUntil: string
}
export interface LinkRef {
  id: number
  note: string | null
}
export interface PlacementRow {
  link?: LinkRef | null
  id: number
  fullName: string | null
  phoneMasked: string | null
  testId: number
  testTitle: string
  kind: PlacementKind
  guest: boolean
  status: AttemptState
  startedAt: string
  submittedAt: string | null
  overallBand: number | null
  overallLevel: PlacementResult['overallLevel']
}
export type PlacementDetail = Omit<PlacementRow, 'phoneMasked'> & {
  phone: string | null
  skills: PlacementResult['skills'] | null
  session?: SessionTime | null
  manualSkills?: ManualSkills | null
  pendingSkills?: string[]
  examCode?: string | null
}
export type PlacementFilters = { q: string; testId: string; sessionId: string; linkId: string; status: string }

const RESULTS = '/admin/placement/results'
const LINKS = '/admin/placement/links'
const SESSIONS = '/admin/placement/sessions'
const GRADING = '/admin/placement/grading'
export const REFRESH_MS = 10_000

export const usePlacementRows = (f: PlacementFilters, page: number) => usePagedList<PlacementRow>('placement-results', RESULTS, f, page)
export const usePlacementResultTests = () =>
  useQuery({ queryKey: ['admin', 'placement-result-tests'], queryFn: () => api<{ id: number; title: string }[]>(`${RESULTS}/tests`) })
// Các link đã có lượt làm, cho ô lọc.
export const useResultLinks = () =>
  useQuery({ queryKey: ['admin', 'placement-result-links'], queryFn: () => api<(LinkRef & { testTitle: string })[]>(`${RESULTS}/links`) })
export const usePlacementDetail = (id: string) =>
  useQuery({ queryKey: ['admin', 'placement-result', id], queryFn: () => api<PlacementDetail>(`${RESULTS}/${id}`), retry: false })

export interface PlacementLink {
  id: number
  testId: number
  testTitle: string
  maxUses: number
  usedCount: number
  expiresAt: string
  revokedAt: string | null
  note: string | null
  createdAt: string
}
export type LinkAttempt = Pick<PlacementRow, 'id' | 'fullName' | 'phoneMasked' | 'startedAt' | 'status'>
export const usePlacementLinks = (q: string, page: number) => usePagedList<PlacementLink>('placement-links', LINKS, { q }, page)
export const usePlacementLink = (id: string) =>
  useQuery({ queryKey: ['admin', 'placement-link', id], queryFn: () => api<PlacementLink>(`${LINKS}/${id}`), retry: false })
export const useLinkAttempts = (id: string, page: number, enabled: boolean) =>
  usePagedList<LinkAttempt>(['placement-link-attempts', id], `${LINKS}/${id}/attempts`, {}, page, { enabled })

export type SessionScope = 'UPCOMING' | 'PAST'
export type PlacementSession = SessionTime & { capacity: number; booked: number; status: 'OPEN' | 'CANCELLED'; roomUrl?: string | null }
export const usePlacementSessions = (scope: SessionScope, page: number) => usePagedList<PlacementSession>('placement-sessions', SESSIONS, { scope }, page)
// Ô lọc "Ca": sắp tới rồi đã qua. shortcut: mỗi phạm vi 100 ca gần nhất, nhiều hơn thì cần ô tìm ca.
export const useSessionOptions = () =>
  useQuery({
    queryKey: ['admin', 'placement-session-options'],
    queryFn: async () => {
      const get = (scope: SessionScope) => api<Page<PlacementSession>>(`${SESSIONS}?scope=${scope}&page=1&limit=100`)
      const [next, past] = await Promise.all([get('UPCOMING'), get('PAST')])
      return [...next.data, ...past.data]
    },
  })

export type GradeSkill = 'WRITING' | 'SPEAKING'
export interface GradingRow {
  attemptId: number
  skill: GradeSkill
  fullName: string | null
  phoneMasked: string | null
  testTitle: string
  sessionId: number | null
  sessionStartsAt: string | null
  submittedAt: string
  holder: { id: number; name: string } | null
  mine: boolean
  band: number | null
  gradedAt: string | null
  requestedAt?: string | null // đang chờ duyệt "xin thi ngay"
}
export interface WritingQuestion {
  id: number
  groupId?: number | null
  instruction?: string | null
  prompt: string
  promptHtml?: string | null
  payload?: { task?: string; requiredWords?: number } | null
  media?: QuestionMedia[]
  text: string | null
  wordCount: number
}
// Phần chấm của một kỹ năng; Viết nằm ở gốc của GradingDetail, Nói ở trường speaking.
export interface PartState {
  holder: { id: number; name: string } | null
  mine: boolean
  canRelease: boolean
  band: number | null
  comment: string | null
}
export interface SpeakingQuestion extends Omit<WritingQuestion, 'payload' | 'text' | 'wordCount'> {
  payload?: { part?: number; prompt?: string; cueCard?: string[] } | null
}
export interface SpeakingPart extends PartState {
  questions: SpeakingQuestion[]
  groups?: BankGroup[]
  requestedAt?: string | null
  invitedAt: string | null
  roomUrl: string | null
  sessionId: number | null // ca thi Nói
  sessionRoomUrl: string | null
  absentAt: string | null
  retake: boolean
  available: boolean
}
export type GradingDetail = Omit<GradingRow, 'skill'> & {
  speaking?: SpeakingPart | null
  phone: string | null
  skills: PlacementResult['skills'] | null
  writing: { questions: WritingQuestion[]; groups?: BankGroup[] }
  comment: string | null
  canRelease: boolean
}
export const useGradingRows = (f: { sessionId: string; skill: string; status: string }, page: number) =>
  usePagedList<GradingRow>('placement-grading', GRADING, f, page, { refetchInterval: REFRESH_MS })
export const useGradingDetail = (id: string) =>
  useQuery({ queryKey: ['admin', 'placement-grade', id], queryFn: () => api<GradingDetail>(`${GRADING}/${id}`), retry: false, refetchInterval: REFRESH_MS })

const send = <T,>(method: string, path: string, body?: unknown) => api<T>(path, { method, body: body === undefined ? undefined : JSON.stringify(body) })

export type LinkBody = { testId: number; maxUses: number; expiresAt: string; note?: string }
export type GradeBody = { band: number; comment: string }
export type SessionBody = { startsAt: string; entryUntil: string; capacity: number; roomUrl: string | null }
export const placementWrites = {
  createLink: (body: LinkBody) => send<{ id: number; url: string }>('POST', LINKS, body),
  revokeLink: (id: number) => send<unknown>('POST', `${LINKS}/${id}/revoke`),
  saveSession: (id: number | null, body: SessionBody) => send<unknown>(id ? 'PUT' : 'POST', id ? `${SESSIONS}/${id}` : SESSIONS, body),
  cancelSession: (id: number) => send<unknown>('POST', `${SESSIONS}/${id}/cancel`),
  removeFromSession: (sessionId: number, attemptId: number) => send<unknown>('DELETE', `${SESSIONS}/${sessionId}/attempts/${attemptId}`),
  claim: (attemptId: number) => send<unknown>('POST', `${GRADING}/${attemptId}/claim`),
  release: (attemptId: number) => send<unknown>('POST', `${GRADING}/${attemptId}/release`),
  grade: (attemptId: number, body: GradeBody) => send<unknown>('PUT', `${GRADING}/${attemptId}/writing`, body),
  claimSpeaking: (attemptId: number) => send<unknown>('POST', `${GRADING}/${attemptId}/speaking/claim`),
  releaseSpeaking: (attemptId: number) => send<unknown>('POST', `${GRADING}/${attemptId}/speaking/release`),
  gradeSpeaking: (attemptId: number, body: GradeBody) => send<unknown>('PUT', `${GRADING}/${attemptId}/speaking`, body),
  invite: (attemptId: number, roomUrl: string | null) => send<unknown>('POST', `${GRADING}/${attemptId}/speaking/invite`, { roomUrl }),
  decline: (attemptId: number) => send<unknown>('POST', `${GRADING}/${attemptId}/speaking/decline`),
  absent: (attemptId: number) => send<unknown>('POST', `${GRADING}/${attemptId}/speaking/absent`),
  setRoom: (sessionId: number, roomUrl: string | null) => send<unknown>('PATCH', `${SESSIONS}/${sessionId}/room`, { roomUrl }),
}

// Lỗi cũng làm mới dữ liệu: 409 (ca đã hủy, người khác đã nhận bài) nghĩa là màn đang cũ.
export function usePlacementWrite<T = unknown>() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (call: () => Promise<T>) => call(),
    onSettled: () => qc.invalidateQueries({ queryKey: ['admin'] }),
  })
}
