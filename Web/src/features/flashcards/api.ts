import { useQuery } from '@tanstack/react-query'
import { api } from '../../lib/api'

export interface Flashcard {
  id: number
  word: string
  partOfSpeech: string | null
  pronunciation: string | null
  audioAssetId: number | null
  meaning: string | null
  example: string | null
  imageAssetId: number | null
  audioUrl: string | null
  imageUrl: string | null
}

export interface FlashcardProgress {
  flippedCardIds: number[]
  rememberedCardIds: number[]
  completedAt: string | null
}

// FR-LMS-08: available = luyện được; openSession = đang có phiên dở.
export interface PracticeState {
  available: boolean
  openSession: boolean
}

export interface StudyView {
  courseId: number
  set: { id: number; topicId: number; title: string }
  cards: Flashcard[]
  progress: FlashcardProgress
  practice?: PracticeState
}

export interface CardAction {
  flipped: boolean
  remembered?: boolean
}

export const fetchStudy = (setId: number) => api<StudyView>(`/me/flashcard-sets/${setId}`)

// gcTime 0: vào lại màn học luôn đọc tiến độ mới để khôi phục đúng.
export const useStudy = (setId: number) =>
  useQuery({
    queryKey: ['me', 'flashcards', setId],
    queryFn: () => fetchStudy(setId),
    gcTime: 0,
    staleTime: Infinity,
    retry: false,
  })

export const saveCard = (setId: number, cardId: number, action: CardAction) =>
  api<FlashcardProgress>(`/me/flashcard-sets/${setId}/cards/${cardId}`, { method: 'PUT', body: JSON.stringify(action) })
