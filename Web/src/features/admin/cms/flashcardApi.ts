import { useQuery } from '@tanstack/react-query'
import { api } from '../../../lib/api'
import type { Flashcard } from '../../flashcards/api'
import type { VocabQuestion } from '../../flashcards/practiceApi'
import type { FlashcardSetSummary } from './api'

export interface FlashcardSetView {
  set: FlashcardSetSummary
  cards: Flashcard[]
  practice?: PracticeReadiness
}

// FR-LMS-08: dữ liệu của bộ cho bài luyện tự sinh. badExampleCardIds: có ví dụ nhưng không chứa đúng từ.
export interface PracticeReadiness {
  enough: boolean
  minCards: number
  images: number
  audios: number
  examples: number
  badExampleCardIds: number[]
}

export type CardBody = Pick<Flashcard, 'word' | 'partOfSpeech' | 'pronunciation' | 'audioAssetId' | 'meaning' | 'example' | 'imageAssetId'>

const BASE = '/admin/cms'
const send = <T>(method: string, path: string, body?: unknown) =>
  api<T>(`${BASE}${path}`, { method, body: body === undefined ? undefined : JSON.stringify(body) })

// Khóa nằm dưới ['admin','cms'] nên mọi lệnh ghi CMS làm mới bộ đang mở.
export const useFlashcardSet = (id: number) =>
  useQuery({ queryKey: ['admin', 'cms', 'flashcard-set', id], queryFn: () => api<FlashcardSetView>(`${BASE}/flashcard-sets/${id}`) })

// Mỗi lần gọi máy chủ sinh một phiên khác; gcTime 0 để mở lại thấy theo thẻ mới nhất.
export const usePracticePreview = (id: number) =>
  useQuery({
    queryKey: ['admin', 'cms', 'flashcard-set', id, 'practice-preview'],
    queryFn: () => api<VocabQuestion[]>(`${BASE}/flashcard-sets/${id}/practice-preview`),
    gcTime: 0,
    refetchOnWindowFocus: false,
  })

export const flashcardWrites = {
  setPractice: (id: number, enabled: boolean) => send<FlashcardSetView>('PUT', `/flashcard-sets/${id}/practice`, { enabled }),
  create: (topicId: number, title: string, sectionId: number) =>
    send<FlashcardSetView>('POST', `/topics/${topicId}/flashcard-sets`, { title, sectionId }),
  rename: (id: number, title: string) => send<FlashcardSetView>('PATCH', `/flashcard-sets/${id}`, { title }),
  addCard: (id: number, b: CardBody) => send<FlashcardSetView>('POST', `/flashcard-sets/${id}/cards`, b),
  updateCard: (id: number, cardId: number, b: CardBody) => send<FlashcardSetView>('PUT', `/flashcard-sets/${id}/cards/${cardId}`, b),
  deleteCard: (id: number, cardId: number) => send<FlashcardSetView>('DELETE', `/flashcard-sets/${id}/cards/${cardId}`),
  reorder: (id: number, cardIds: number[]) => send<FlashcardSetView>('PUT', `/flashcard-sets/${id}/order`, { cardIds }),
  copyGlossary: (id: number, lessonId: number, glossaryIds: number[]) =>
    send<FlashcardSetView>('POST', `/flashcard-sets/${id}/glossary`, { lessonId, glossaryIds }),
}
