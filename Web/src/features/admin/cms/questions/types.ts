// Kiểu dữ liệu khớp DTO backend (CmsQuestionDtos, QuestionGroupDtos, QuestionMediaDtos, ListeningDtos, CmsDtos).
// payload/answerKey là JSON tự do theo từng dạng nên dùng Obj.
// eslint-disable-next-line @typescript-eslint/no-explicit-any
export type Obj = Record<string, any>

import { cmsLabelOf, isAutoGraded, type QuestionType } from '../../../exercises/questionTypes'

// Danh mục dạng câu lấy từ questionTypes.generated.json (D-193); CMS hiện nhãn Việt kèm tên IELTS gốc.
export type { QuestionType }
export { usesChoices } from '../../../exercises/questionTypes'
export const typeLabel = cmsLabelOf

export const TOPIC_TAGS = [
  { code: 'CONNECTIVE', label: 'Từ nối' },
  { code: 'GRAMMAR', label: 'Ngữ pháp' },
] as const
export type TopicTag = (typeof TOPIC_TAGS)[number]['code']

export const SKILLS = ['LISTENING', 'READING', 'GRAMMAR'] as const
// Dạng không tự chấm không gắn kỹ năng (D-164).
export const takesSkill = isAutoGraded
export const DISPLAY_SIZES = [
  ['SM', 'Nhỏ (33%)'],
  ['MD', 'Vừa (50%)'],
  ['LG', 'Lớn (75%)'],
  ['FULL', 'Toàn khung (100%)'],
] as const

export interface CourseView {
  id: number
  title: string
  deliveryMode?: string
}
export interface LessonView {
  id: number
  title: string
}
export type TopicSkill = 'LISTENING' | 'READING' | 'WRITING' | 'SPEAKING' | 'GRAMMAR_VOCAB'
export interface CourseTree {
  course: CourseView
  levels: { level: { id: number; title: string }; topics: { topic: { id: number; title: string; skill?: TopicSkill | null }; lessons: LessonView[] }[] }[]
}

export type PlacementKind = 'IELTS' | 'CEFR'

export interface BankView {
  id: number
  topicId: number
  lessonId: number | null
  title: string
  isTrial: boolean
  status: 'DRAFT' | 'PUBLISHED'
  questionCount: number
  timeLimitSec: number | null
  mode: 'PRACTICE' | 'EXAM'
  purpose: 'COURSE' | 'PLACEMENT' | 'PRACTICE_SET'
  placementKind: PlacementKind | null
  playbackMode: 'FREE' | 'EXAM' | 'LOCKED'
  playLimit: number | null
  // Ngưỡng đạt % của bộ bài (D-145); backend có thể chưa trả.
  passPct?: number | null
  // D-161: bộ thuộc khóa IELTS (cho soạn kiểu IELTS_*) và kỹ năng của topic chứa bộ.
  ielts?: boolean
  skill?: string | null
}
export interface ChoiceView {
  id: number
  label: string
  content: string
  contentHtml: string | null
  isCorrect: boolean
  explanation: string | null
}
export interface MediaView {
  assetId: number
  url: string
  width: number
  height: number
  role: 'INLINE' | 'DIAGRAM'
  displaySize: string
  altText: string
}
export interface QuestionDetail {
  id: number
  bankId: number
  type: QuestionType
  variant?: string | null
  topicTags?: TopicTag[]
  prompt: string
  payload: Obj | null
  answerKey: Obj | null
  choices: ChoiceView[]
  explanation: string | null
  sortOrder: number
  grammarElementCodes: string[]
  answerVersion: number
  regradeRequired: boolean
  skill: string | null
  instruction: string | null
  media: MediaView[]
  groupId: number | null
  promptHtml: string | null
  transcriptExcerpt: string | null
}
// regradeRequired đúng ngay khi câu có bài nộp; chỉ phải chấm lại khi đáp án đã đổi (answerVersion tăng).
export const needsRegrade = (q: Pick<QuestionDetail, 'answerVersion' | 'regradeRequired'>) => q.regradeRequired && q.answerVersion > 1
export interface GroupView {
  id: number
  bankId: number
  sortOrder: number
  title: string | null
  instruction: string | null
  passageHtml: string | null
  audioAssetId: number | null
  audioDurationMs: number | null
  transcriptHtml: string | null
  videoAssetId: number | null
  videoYoutubeId: string | null
  videoDurationSec?: number | null // D-159: thời lượng video YouTube do CMS nhập
  videoUrl?: string | null // D-248: link ký có hạn của video tải lên, để đặt mốc Clip phản xạ trong form câu
  // D-154: bố cục dùng chung của dạng IELTS/Nghe; kind xem layout/layoutModel.ts.
  layout?: Obj | null
  // D-182: nhóm con trỏ lên Phần (một cấp); playLimit riêng của Phần, null = theo bộ.
  partId?: number | null
  playLimit?: number | null
}
export interface BankDetail {
  bank: BankView
  questions: QuestionDetail[]
  groups: GroupView[]
  topicLessons?: LessonView[]
}
export interface GrammarElement {
  id: number
  code: string
  name: string
  colorHex: string
}
export interface RuleView {
  ruleId: number | null
  playLimit: number
  passPctTotal: number
  hintEveryN: number
  wrongThreshold: number
  groupThresholds: { groupId: number; passPct: number }[]
  thresholdMode: 'TOTAL' | 'PART'
}

export interface ChoiceDraft {
  uid: string
  label: string
  contentHtml: string
  isCorrect: boolean
  explanation: string
}
export interface MediaDraft {
  assetId: number
  url: string
  role: 'INLINE' | 'DIAGRAM'
  displaySize: string
  altText: string
}
// Trạng thái soạn một câu; payload/answerKey giữ đúng dạng JSON gửi lên backend.
export interface Draft {
  type: QuestionType
  variant: string | null
  topicTags: TopicTag[]
  promptHtml: string
  instruction: string
  explanation: string
  groupId: number | null
  skill: string
  transcriptExcerpt: string
  grammarCodes: string[]
  choices: ChoiceDraft[]
  payload: Obj
  answerKey: Obj
  media: MediaDraft[]
}
