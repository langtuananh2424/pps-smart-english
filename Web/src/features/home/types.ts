// Kiểu dữ liệu khớp JSON backend của trang chủ học viên.
export interface MeStats {
  xp: number
  streakCurrent: number
  streakBest: number
  lastActiveDate: string | null
  title: string
  nextTitle: string | null
  nextTitleXp: number | null
  titleXp?: number // mốc XP của danh hiệu hiện tại (máy chủ cũ không có: coi như 0)
  activeToday: boolean
  weekDays: string[] // YYYY-MM-DD, ngày đã học trong tuần T2-CN (giờ VN)
}

export interface MyCourse {
  courseId: number
  slug: string
  title: string
  targetType: string
  status: 'ACTIVE' | 'EXPIRED' | 'TRIAL'
  expiresAt: string | null
  lastActivityAt: string | null
  completedLessons: number
  totalLessons: number
  answeredQuestions: number
  correctQuestions: number
  bonus?: boolean // chỉ có quyền mở kèm (FR-COM-08): chưa được thi
}

export type TopicStatus = 'DONE' | 'IN_PROGRESS' | 'NOT_STARTED' | 'LOCKED'

export type Skill = 'LISTENING' | 'READING' | 'WRITING' | 'SPEAKING' | 'GRAMMAR_VOCAB'

export interface RoadmapLesson {
  id: number
  title: string
  type: string
  durationSec: number | null
  order: number
  completed: boolean
  watchedSec: number
  maxPositionSec: number | null
  lastWatchedAt: string | null
  steps?: boolean // bài học theo bước (FR-LMS-05)
}

export interface RoadmapBank {
  id: number
  title: string
  lessonId: number
  questionCount: number
}

// Phần học trong unit (FR-LMS-06): mục xen kẽ bài giảng và bộ bài tập theo thứ tự máy chủ trả.
export type SectionSkill = 'VOCABULARY' | 'GRAMMAR' | 'LISTENING' | 'READING' | 'WRITING' | 'SPEAKING'
export interface SectionItem {
  kind: 'LESSON' | 'BANK' | 'FLASHCARD'
  id: number
}
// Bộ thẻ từ (FR-LMS-07); completed = đã lật hết thẻ.
export interface RoadmapFlashcard {
  id: number
  title: string
  cardCount: number
  completed: boolean
}
export interface RoadmapSection {
  id: number | null // null = nhóm "Khác" (mục chưa xếp phần)
  title: string | null
  skill: SectionSkill | null
  items: SectionItem[]
}

export interface RoadmapTopic {
  id: number
  title: string
  skill: Skill | null
  isFreeTrial: boolean
  locked: boolean
  lockReason?: 'PAYWALL' | 'SEQUENTIAL' | null
  completedLessons: number
  totalLessons: number
  xpEarned: number
  status: TopicStatus
  lessons: RoadmapLesson[]
  banks: RoadmapBank[]
  flashcards?: RoadmapFlashcard[]
  sections?: RoadmapSection[] // máy chủ cũ chưa có: coi như rỗng
}

export interface RoadmapLevel {
  id: number
  code: string
  title: string
  topics: RoadmapTopic[]
}

export interface Resume {
  lessonId: number
  lessonTitle: string
  lessonOrder: number
  topicId: number
  topicTitle: string
  levelId: number
  levelCode: string
  levelTitle: string
  completedInTopic: number
  totalInTopic: number
  positionSec: number
  durationSec: number | null
}

export interface Roadmap {
  levels: RoadmapLevel[]
  resume: Resume | null
}

export interface TodayTask {
  kind: 'VIDEO' | 'STEPS' | 'EXERCISE' | 'WRITING'
  title: string
  subtitle: string | null
  lessonId: number | null
  bankId: number | null
  questionId: number | null
  remainingSec: number | null
  questionCount: number | null
  doneToday: boolean
}

export interface Today {
  courseId: number
  tasks: TodayTask[]
  doneCount: number
  total: number
}

export interface Quota {
  pool: number
  bonusWallets?: Record<number, number> // khóa mở kèm -> khóa chính trả lượt
  courses: { courseId: number; courseTitle: string; period: string; quota: number; used: number; remaining: number; resetsAt: string }[]
}

export interface CamMessage {
  kind: 'GREETING' | 'IN_PROGRESS_ATTEMPT' | 'STREAK' | 'COURSE_EXPIRING' | 'UNREAD'
  text: string
  action: { label: string; path: string } | null
}
