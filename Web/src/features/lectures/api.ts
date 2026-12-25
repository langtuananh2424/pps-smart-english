import { useQuery } from '@tanstack/react-query'
import { api, postJson } from '../../lib/api'
import type { CourseDetail } from '../courses/types'

export interface LessonVideo {
  source: 'STORAGE' | 'YOUTUBE'
  url?: string
  ref?: string
  expiresAt?: string
}

export interface Cue { startMs: number; endMs: number; text: string }
export interface GlossaryEntry {
  id: number
  phrase: string
  partOfSpeech: string | null
  meaningVi: string
  example: string | null
  source: 'MANUAL' | 'WIKTIONARY'
  phones: string | null // FR-AI-05, D-242: token IPA espeak cách nhau dấu cách ("k æ t"); null thì không luyện phát âm được
  stressedPhones?: string | null // D-241: bản có dấu nhấn ("K AE1 T") để hiện IPA; thiếu thì IPA không dấu nhấn
}

export interface LessonDetail {
  id: number
  title: string
  type: string
  durationSec: number | null
  video: LessonVideo | null // null: bài chưa tải video lên
  presentation?: 'VIDEO' | 'STEPS' // FR-LMS-05
  subtitles?: { en: Cue[]; vi: Cue[] } // D-172; chỉ có khi qua cùng cổng với video
  glossary?: GlossaryEntry[] // D-173
  courseId: number
  courseSlug: string
  courseTitle: string
  topicId: number
  topicTitle: string
  levelId: number
}

export interface LessonProgress {
  lessonId: number
  watchedSec: number
  maxPositionSec: number
  completed: boolean
  completedAt: string | null
}

export interface ProgressBody {
  positionSec: number
  watchedDeltaSec: number
}

// URL ký hết hạn sau 120 phút: không tự refetch (đổi src sẽ làm video tải lại), chỉ refetch khi media lỗi.
export const useLesson = (id: number) =>
  useQuery({
    queryKey: ['lesson', id],
    queryFn: () => api<LessonDetail>(`/lessons/${id}`),
    staleTime: Infinity,
    refetchOnWindowFocus: false,
  })

export const lessonProgressKey = (id: number) => ['lesson', id, 'progress']

export const useLessonProgress = (id: number, enabled: boolean) =>
  useQuery({ queryKey: lessonProgressKey(id), queryFn: () => api<LessonProgress>(`/lessons/${id}/progress`), enabled })

export const postLessonProgress = (id: number, body: ProgressBody) => postJson<unknown>(`/lessons/${id}/progress`, body)

// Cùng khóa cache với useTrial để không gọi lại.
export const useCatalogDetail = (slug: string | undefined, enabled: boolean) =>
  useQuery({
    queryKey: ['catalog', 'course', slug],
    queryFn: () => api<CourseDetail>(`/catalog/courses/${encodeURIComponent(slug ?? "")}`),
    enabled: enabled && !!slug,
  })

// Điều kiện mở unit (FR-LMS-04); hàng nào null thì unit không có điều kiện đó.
export interface UnitGate {
  topicId: number
  locked: boolean
  openedEarly: boolean
  blockingTopicId: number | null
  blockingTitle: string | null
  lectures: { completed: number; total: number; requiredPercent: number; currentPercent: number } | null
  exercises: { completed: number; total: number } | null
  chapterTest: { submitted: boolean } | null
  flashcards?: { completed: number; total: number } | null
}

export const useUnitGate = (courseId: number, topicId: number) =>
  useQuery({
    queryKey: ['me', 'unit-gate', courseId, topicId],
    queryFn: () => api<UnitGate>(`/me/courses/${courseId}/units/${topicId}/gate`),
    retry: false,
  })
