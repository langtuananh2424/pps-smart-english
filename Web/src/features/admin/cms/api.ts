import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../lib/api'
import { usePagedList } from '../api'

export type Status = 'DRAFT' | 'PUBLISHED'
export type Kind = 'courses' | 'levels' | 'topics' | 'lessons'
export type DeleteKind = Kind | 'banks' | 'flashcard-sets'
// Tên tiếng Anh trong ngoặc là nhãn học viên thấy ở bộ lọc màn Bài giảng.
export const TOPIC_SKILL_OPTIONS = [
  ['LISTENING', 'Nghe (Listening)'],
  ['READING', 'Đọc (Reading)'],
  ['WRITING', 'Viết (Writing)'],
  ['SPEAKING', 'Nói (Speaking)'],
  ['GRAMMAR_VOCAB', 'Ngữ pháp & Từ vựng'],
] as const
export const LESSON_TYPES = ['THEORY', 'VOCABULARY', 'GRAMMAR', 'SKILLS', 'REVIEW'] as const
export const LESSON_TYPE_OPTIONS = [
  ['THEORY', 'Lý thuyết'],
  ['VOCABULARY', 'Từ vựng'],
  ['GRAMMAR', 'Ngữ pháp'],
  ['SKILLS', 'Kỹ năng'],
  ['REVIEW', 'Chữa bài'],
] as const
export const LESSON_TYPE_HINT = 'Phân loại riêng bài này, chỉ người soạn thấy.'
export const lessonTypeLabel = (t: string) => LESSON_TYPE_OPTIONS.find(([k]) => k === t)?.[1] ?? t

export interface CourseView {
  id: number
  slug: string
  title: string
  description: string | null
  targetType: string | null
  status: Status
  sequential: boolean
  ielts: boolean // D-161
  lessonCompletePercent: number
  examUnlockPercent: number
  examRetakes: number
  aiPeriod?: 'WEEK' | 'MONTH' // D-31: lượt chấm AI định kỳ của khóa
  aiPeriodQuota?: number
  deliveryMode: string
  bandFrom?: number | null
  bandTo?: number | null
  thumbnailAssetId?: number | null
  thumbnailUrl?: string | null
  // D-228: danh mục khóa; D-247: kỹ năng khóa tập trung luyện, rỗng = khóa toàn diện. Tùy chọn khi máy chủ cũ chưa trả.
  categoryId?: number | null
  categoryName?: string | null
  skills?: string[]
}
// D-228: danh mục khóa; courseCount gồm cả khóa nháp, còn khóa thì không xóa được.
export interface CourseCategory { id: number; name: string; sortOrder: number; courseCount: number }
export interface LevelView { id: number; courseId: number; code: string; title: string; sortOrder: number; status: Status }
export interface TopicView { id: number; levelId: number; title: string; sortOrder: number; isFreeTrial: boolean; skill: string | null; status: Status }
export interface LessonBankSummary {
  id: number
  title: string
  status: Status
  mode: string
}
export interface LessonView {
  id: number
  topicId: number
  type: string
  title: string
  durationSec: number | null
  sortOrder: number
  status: Status
  videoSource: string | null
  videoRef: string | null
  presentation?: 'VIDEO' | 'STEPS' // FR-LMS-05
  estimatedMinutes?: number | null
  learningObjective?: string | null
  videoUrl?: string | null // D-171: URL ký để xem thử video tải lên
  subtitles?: SubtitleInfo[]
  banks?: LessonBankSummary[]
}
export interface SubtitleInfo { lang: SubtitleLang; cueCount: number; updatedAt: string }
export type SubtitleLang = 'en' | 'vi'
export interface GlossaryItem {
  id: number
  phrase: string
  partOfSpeech: string | null
  meaningVi: string
  example: string | null
  source: 'MANUAL' | 'WIKTIONARY'
  // FR-AI-05, D-242: chuỗi âm IPA espeak ("h ə l oʊ"). Tạo mới để trống thì máy chủ lấy từ từ điển; khi sửa gửi "" để tính lại theo cụm từ.
  phones: string | null
  stressedPhones: string | null // D-241: chỉ đọc; bản có dấu nhấn để dựng IPA, máy chủ tự tính
}
export type GlossaryBody = Partial<Omit<GlossaryItem, 'id' | 'stressedPhones'>>
export interface DictionaryHit { word: string; partOfSpeech: string | null; meaningVi: string; example: string | null }
// Phần học của chủ đề (FR-LMS-06). version dùng để phát hiện người khác vừa sửa bố cục.
export interface LayoutItem { kind: 'LESSON' | 'BANK' | 'FLASHCARD'; id: number }
export interface FlashcardSetSummary { id: number; topicId: number; title: string; status: Status; practiceEnabled?: boolean }
export interface LayoutSection { id: number | null; title: string; skill: string | null; items: LayoutItem[] }
export interface TopicLayout { version: number; sections: LayoutSection[]; unsectioned: LayoutItem[] }
export type LayoutBody = TopicLayout
// layout/banks tùy chọn: máy chủ cũ chưa trả thì coi như chủ đề không chia phần.
export interface TopicNode { topic: TopicView; lessons: LessonView[]; layout?: TopicLayout; banks?: LessonBankSummary[]; flashcardSets?: FlashcardSetSummary[] }
export interface LevelNode { level: LevelView; topics: TopicNode[] }
export interface CourseTree { course: CourseView; levels: LevelNode[] }

// FR-ADM-01/02: xóa cả nhánh; xem trước số mục sẽ xóa và lý do bị chặn (có học viên đăng ký, lượt làm bài...).
export interface DeletePreview {
  counts: { levels: number; topics: number; lessons: number; banks: number; questions: number; flashcardSets?: number }
  blockers: string[]
}

const BASE = '/admin/cms'
const KEY = ['admin', 'cms'] as const

export const useCourses = (q: string, page: number) => usePagedList<CourseView>(['cms', 'courses'], `${BASE}/courses`, { q }, page)

// Chỉ gọi khi mở xác nhận xóa; gcTime 0 để lần mở sau luôn đếm lại.
export const useDeletePreview = (kind: DeleteKind, id: number) =>
  useQuery({ queryKey: [...KEY, 'delete-preview', kind, id], queryFn: () => api<DeletePreview>(`${BASE}/${kind}/${id}/delete-preview`), gcTime: 0, retry: false })

export const useCourseCategories = () =>
  useQuery({
    queryKey: [...KEY, 'course-categories'],
    // Máy chủ cũ chưa có API này thì coi như chưa có danh mục, không làm vỡ trang khóa học.
    queryFn: async () => {
      const r = await api<CourseCategory[]>(`${BASE}/course-categories`)
      return Array.isArray(r) ? r : []
    },
  })

export const useCourseTree = (id: string) =>
  useQuery({ queryKey: [...KEY, 'tree', id], queryFn: () => api<CourseTree>(`${BASE}/courses/${id}`) })

const send = <T>(method: string, path: string, body?: unknown) =>
  api<T>(`${BASE}${path}`, { method, body: body === undefined ? undefined : JSON.stringify(body) })

export const cmsWrites = {
  createCourse: (b: { slug: string; title: string; description?: string; targetType?: string; categoryId?: number; skills?: string[] }) =>
    send<CourseView>('POST', '/courses', b),
  createCategory: (b: { name: string; sortOrder?: number }) => send<CourseCategory>('POST', '/course-categories', b),
  patchCategory: (id: number, b: { name?: string; sortOrder?: number }) => send<CourseCategory>('PATCH', `/course-categories/${id}`, b),
  removeCategory: (id: number) => send<void>('DELETE', `/course-categories/${id}`),
  patchCourse: (id: number, b: Partial<Omit<CourseView, 'id' | 'status'>>) => send<CourseView>('PATCH', `/courses/${id}`, b),
  create: (parent: `${'courses' | 'levels' | 'topics'}/${number}`, child: 'levels' | 'topics' | 'lessons', b: object) =>
    send<unknown>('POST', `/${parent}/${child}`, b),
  patch: (kind: Exclude<Kind, 'courses'>, id: number, b: object) => send<unknown>('PATCH', `/${kind}/${id}`, b),
  putLayout: (topicId: number, b: LayoutBody) => send<TopicLayout>('PUT', `/topics/${topicId}/layout`, b),
  // D-232: nhân bản phần kèm nội dung; trả bố cục mới, bản sao là nháp.
  duplicateSection: (topicId: number, sectionId: number, version: number) =>
    send<TopicLayout>('POST', `/topics/${topicId}/sections/${sectionId}/duplicate`, { version }),
  remove: (kind: Kind | 'flashcard-sets', id: number) => send<void>('DELETE', `/${kind}/${id}`),
  setPublished: (kind: Kind | 'flashcard-sets', id: number, published: boolean) => send<unknown>('POST', `/${kind}/${id}/${published ? 'publish' : 'unpublish'}`),
  // Phụ đề gửi multipart nên không qua send() (JSON).
  putSubtitle: (lessonId: number, lang: SubtitleLang, form: FormData) => api<SubtitleInfo>(`${BASE}/lessons/${lessonId}/subtitles/${lang}`, { method: 'PUT', body: form }),
  deleteSubtitle: (lessonId: number, lang: SubtitleLang) => send<void>('DELETE', `/lessons/${lessonId}/subtitles/${lang}`),
  addGlossary: (lessonId: number, b: GlossaryBody) => send<GlossaryItem>('POST', `/lessons/${lessonId}/glossary`, b),
  patchGlossary: (id: number, b: GlossaryBody) => send<GlossaryItem>('PATCH', `/glossary/${id}`, b),
  deleteGlossary: (id: number) => send<void>('DELETE', `/glossary/${id}`),
}

export const useGlossary = (lessonId: number) =>
  useQuery({ queryKey: [...KEY, 'glossary', lessonId], queryFn: () => api<GlossaryItem[]>(`${BASE}/lessons/${lessonId}/glossary`) })

export const searchDictionary = (q: string) => api<DictionaryHit[]>(`${BASE}/dictionary?q=${encodeURIComponent(q)}`)

// Mọi lệnh ghi CMS xong thì làm mới danh sách và cây khóa học.
export function useCmsWrite<V, R>(fn: (v: V) => Promise<R>) {
  const qc = useQueryClient()
  return useMutation({ mutationFn: fn, onSuccess: () => qc.invalidateQueries({ queryKey: KEY }) })
}
