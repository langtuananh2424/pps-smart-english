import { useQuery } from '@tanstack/react-query'
import { api } from '../../lib/api'

export type VocabKind = 'MEANING_CHOICE' | 'IMAGE_CHOICE' | 'MATCH' | 'LISTEN_CHOICE' | 'SPELL' | 'GAP'

export interface VocabOption {
  id: number
  text: string
  imageUrl?: string
}

// Mỗi dạng dùng một trường: option (chọn), matches (từ -> nghĩa), order (chữ cái), text (gõ).
export interface VocabAnswer {
  option?: number
  matches?: Record<string, number>
  order?: number[]
  text?: string
}

export interface VocabWord {
  word: string
  meaning: string
  example: string | null
}

export interface VocabResult {
  correct?: boolean // vắng khi bỏ qua
  skipped: boolean
  answer?: VocabAnswer
  option?: number
  matches?: Record<string, number>
  text?: string
  words: VocabWord[] // Nối cặp: cùng thứ tự với items
}

export interface VocabQuestion {
  id: number
  kind: VocabKind
  retry: boolean
  word?: string
  meaning?: string
  sentence?: string
  firstLetter?: string
  length?: number
  audioUrl?: string
  items?: VocabOption[]
  options?: VocabOption[]
  result?: VocabResult
}

export interface VocabSummary {
  correctWords: number
  totalWords: number
  wrongWords: VocabWord[]
  first: boolean
}

export interface VocabSession {
  id: number
  setId: number
  courseId: number
  title: string
  questions: VocabQuestion[]
  summary?: VocabSummary
}

export interface AnswerResponse {
  result: VocabResult
  retries: VocabQuestion[]
  summary?: VocabSummary
}

// POST lặp lại trả đúng phiên đang mở nên dùng như truy vấn được. round tăng khi học viên bấm Luyện tiếp.
export const useVocabSession = (setId: number, round: number) =>
  useQuery({
    queryKey: ['me', 'vocab-practice', setId, round],
    queryFn: () => api<VocabSession>(`/me/flashcard-sets/${setId}/practice`, { method: 'POST' }),
    gcTime: 0,
    staleTime: Infinity,
    retry: false,
  })

export const sendAnswer = (sessionId: number, questionId: number, body: { answer: VocabAnswer } | { skipped: true }) =>
  api<AnswerResponse>(`/me/vocab-practices/${sessionId}/answers`, { method: 'POST', body: JSON.stringify({ questionId, ...body }) })

export const useSetXp = (setId: number, enabled: boolean) =>
  useQuery({
    queryKey: ['me', 'xp', 'flashcard-set', setId],
    queryFn: () => api<{ xp: number }>(`/me/xp/flashcard-sets/${setId}`),
    enabled,
    retry: false,
    staleTime: Infinity,
  })
