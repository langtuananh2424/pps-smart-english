import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../lib/api'
import type { PlacementKind, PlacementResult } from '../../placement/types'
import type { BankGroup, QuestionMedia } from '../../practice/types'
import { usePagedList, type Page } from '../api'

// FR-ADM-06 (D-262, D-263): API nhân viên của kiểm tra đầu vào (đặc tả mục 15.4, 17.5).
export type AttemptState = 'IN_PROGRESS' | 'GRADING' | 'DONE'
export type ManualSkills = NonNullable<PlacementResult['manualSkills']>
export interface SessionRef {
  id: number
  name: string
}
export interface PlacementRow {
  session?: SessionRef | null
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
export interface StepProgress {
  skill: string
  status: 'DONE' | 'CURRENT' | 'TODO'
}
export type PlacementDetail = Omit<PlacementRow, 'phoneMasked'> & {
  phone: string | null
  skills: PlacementResult['skills'] | null
  manualSkills?: ManualSkills | null
  pendingSkills?: string[]
  partial?: boolean
  examCode?: string | null
  steps?: StepProgress[] | null
}
export type PlacementFilters = { q: string; testId: string; sessionId: string; status: string }

const RESULTS = '/admin/placement/results'
const SESSIONS = '/admin/placement/sessions'
const GRADING = '/admin/placement/grading'
export const REFRESH_MS = 10_000

export const usePlacementRows = (f: PlacementFilters, page: number) => usePagedList<PlacementRow>('placement-results', RESULTS, f, page)
export const usePlacementResultTests = () =>
  useQuery({ queryKey: ['admin', 'placement-result-tests'], queryFn: () => api<{ id: number; title: string }[]>(`${RESULTS}/tests`) })
// Các ca đã có lượt làm, cho ô lọc.
export const useResultSessions = () =>
  useQuery({ queryKey: ['admin', 'placement-result-sessions'], queryFn: () => api<(SessionRef & { testTitle: string })[]>(`${RESULTS}/sessions`) })
export const usePlacementDetail = (id: string) =>
  useQuery({ queryKey: ['admin', 'placement-result', id], queryFn: () => api<PlacementDetail>(`${RESULTS}/${id}`), retry: false })

export interface PlacementSession {
  id: number
  name: string
  testId: number
  testTitle: string
  url: string | null // trống: link tạo trước D-263, không đọc lại được
  roomUrl: string | null
  maxUses: number // 0 = không giới hạn
  usedCount: number
  expiresAt: string
  closedAt: string | null
  skillOrder: string[] | null
  skills: string[] | null // null = đủ kỹ năng của đề (D-269)
  listenLimit: number // 0 = không giới hạn
  createdAt: string
}
export type SessionAttempt = Pick<PlacementRow, 'id' | 'fullName' | 'phoneMasked' | 'startedAt' | 'status'>
export const usePlacementSessions = (q: string, page: number) => usePagedList<PlacementSession>('placement-sessions', SESSIONS, { q }, page)
export const usePlacementSession = (id: string) =>
  useQuery({ queryKey: ['admin', 'placement-session', id], queryFn: () => api<PlacementSession>(`${SESSIONS}/${id}`), retry: false })
export const useSessionAttempts = (id: string, page: number, enabled: boolean) =>
  usePagedList<SessionAttempt>(['placement-session-attempts', id], `${SESSIONS}/${id}/attempts`, {}, page, { enabled })
// Ô lọc "Ca" ở màn chấm. shortcut: 100 ca đầu, nhiều hơn thì cần ô tìm ca.
export const useSessionOptions = () =>
  useQuery({
    queryKey: ['admin', 'placement-session-options'],
    queryFn: async () => (await api<Page<PlacementSession>>(`${SESSIONS}?page=1&limit=100`)).data,
  })

export type GradeSkill = 'WRITING' | 'SPEAKING'
export interface GradingRow {
  attemptId: number
  skill: GradeSkill
  fullName: string | null
  phoneMasked: string | null
  testTitle: string
  sessionId: number | null
  sessionName: string | null
  submittedAt: string | null
  holder: { id: number; name: string } | null
  mine: boolean
  kind: PlacementKind
  band: number | null
  percent: number | null // D-268: đề CEFR chấm %, level quy ra lúc chấm
  level: PlacementResult['overallLevel']
  gradedAt: string | null
  inRoom: boolean // khách đang ở phần Nói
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
  percent: number | null
  level: PlacementResult['overallLevel']
  comment: string | null
  inRoom?: boolean
}
export interface SpeakingQuestion extends Omit<WritingQuestion, 'payload' | 'text' | 'wordCount'> {
  payload?: { part?: number; prompt?: string; cueCard?: string[] } | null
}
export interface SpeakingPart extends PartState {
  questions: SpeakingQuestion[]
  groups?: BankGroup[]
  roomUrl: string | null
  inRoom: boolean
}
export type GradingDetail = Omit<GradingRow, 'skill' | 'inRoom'> & {
  speaking?: SpeakingPart | null
  phone: string | null
  skills: PlacementResult['skills'] | null
  writing: { questions: WritingQuestion[]; groups?: BankGroup[] } | null // trống: chưa nộp Viết
  comment: string | null
  canRelease: boolean
}
export const useGradingRows = (f: { sessionId: string; skill: string; status: string }, page: number) =>
  usePagedList<GradingRow>('placement-grading', GRADING, f, page, { refetchInterval: REFRESH_MS })
export const useGradingDetail = (id: string) =>
  useQuery({ queryKey: ['admin', 'placement-grade', id], queryFn: () => api<GradingDetail>(`${GRADING}/${id}`), retry: false, refetchInterval: REFRESH_MS })

const send = <T,>(method: string, path: string, body?: unknown) => api<T>(path, { method, body: body === undefined ? undefined : JSON.stringify(body) })

export type GradeBody = ({ band: number } | { percent: number }) & { comment: string }
export type SessionBody = { name: string; testId?: number; roomUrl: string | null; maxUses: number; expiresAt: string; skillOrder: string[]; listenLimit: number; skills?: string[] }
export const placementWrites = {
  saveSession: (id: number | null, body: SessionBody) => send<PlacementSession>(id ? 'PUT' : 'POST', id ? `${SESSIONS}/${id}` : SESSIONS, body),
  closeSession: (id: number) => send<unknown>('POST', `${SESSIONS}/${id}/close`),
  claim: (attemptId: number) => send<unknown>('POST', `${GRADING}/${attemptId}/claim`),
  release: (attemptId: number) => send<unknown>('POST', `${GRADING}/${attemptId}/release`),
  grade: (attemptId: number, body: GradeBody) => send<unknown>('PUT', `${GRADING}/${attemptId}/writing`, body),
  claimSpeaking: (attemptId: number) => send<unknown>('POST', `${GRADING}/${attemptId}/speaking/claim`),
  releaseSpeaking: (attemptId: number) => send<unknown>('POST', `${GRADING}/${attemptId}/speaking/release`),
  gradeSpeaking: (attemptId: number, body: GradeBody) => send<unknown>('PUT', `${GRADING}/${attemptId}/speaking`, body),
  setRoom: (sessionId: number, roomUrl: string | null) => send<unknown>('PATCH', `${SESSIONS}/${sessionId}/room`, { roomUrl }),
}

// Lỗi cũng làm mới dữ liệu: 409 (ca đã đóng, người khác đã nhận bài) nghĩa là màn đang cũ.
export function usePlacementWrite<T = unknown>() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (call: () => Promise<T>) => call(),
    onSettled: () => qc.invalidateQueries({ queryKey: ['admin'] }),
  })
}
