import { api } from '../../../lib/api'

// D-248: khớp ReflexClipService.View của backend. Bước do máy chủ quyết; kết quả bước viết hiện ngay trong lượt (không có điểm số).
export type ClipStage = 'WRITE' | 'REHEARSE' | 'PERFORM'
export interface ClipQuestionView {
  questionId: number
  prompt: string
  hint?: string
  at: number
  maxSeconds: number
  answer?: string // câu viết mới nhất
  round?: number
  passed?: boolean // có khi vòng của câu đã chấm
  level?: 'RIGHT' | 'PARTIAL' | 'WRONG'
  note?: string
  correction?: string // chỉ vòng cuối, câu chưa đạt
  rehearsed: boolean
}
export interface ClipView {
  stage: ClipStage
  round: number
  maxRounds: number
  pending: boolean
  openQuestionIds: number[]
  questions: ClipQuestionView[]
  maxAnswerChars: number
  rehearseVoicedRatio: number
  rehearseSecondsPerWord: number
}

export const clipKey = (attemptId: number) => ['attempt', attemptId, 'reflex-clip'] as const
export const fetchClip = (attemptId: number) => api<ClipView>(`/attempts/${attemptId}/reflex-clip`)
export const submitRound = (attemptId: number, answers: { questionId: number; text: string }[]) =>
  api<ClipView>(`/attempts/${attemptId}/reflex-clip/rounds`, { method: 'POST', body: JSON.stringify({ answers }) })
export const markRehearsed = (attemptId: number, questionId: number) =>
  api<ClipView>(`/attempts/${attemptId}/reflex-clip/rehearsals/${questionId}`, { method: 'POST', body: '{}' })

// Kịch bản đọc ở bước tập nói: câu đã viết đạt, câu chưa đạt thì bản sửa của Cam nếu có.
export const scriptOf = (q: ClipQuestionView) => (!q.passed && q.correction ? q.correction : q.answer ?? '')
export const wordCount = (s: string) => s.trim().split(/\s+/).filter(Boolean).length
