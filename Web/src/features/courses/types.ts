import type { RoadmapSection, Skill } from '../home/types'

// Kiểu dữ liệu khớp JSON backend của catalog và gợi ý khóa.
export interface CourseSummary {
  slug: string
  title: string
  description: string
  targetType: string
  bandFrom: number | null
  bandTo: number | null
  trialLessonCount: number
  priceFromVnd: number | null
  levelCount: number
  lessonCount: number
  thumbnailUrl?: string | null
  // D-228: danh mục để lọc; null khi khóa chưa gán. D-247: kỹ năng khóa tập trung luyện, rỗng = toàn diện.
  category?: CourseCategoryRef | null
  skills?: string[]
}

export interface CourseCategoryRef {
  id: number
  name: string
  sortOrder: number
}

export interface CourseDetail extends CourseSummary {
  courseId: number
  deliveryMode: 'SELF_PACED' | 'CLASS_BASED'
  sequential: boolean // học tuần tự (FR-LMS-04)
  lessonCompletePercent: number // % xem bài giảng để coi là xong
  levels: {
    id: number
    code: string
    title: string
    topics: {
      id: number
      title: string
      skill: Skill | null
      isFreeTrial: boolean
      lessons: { id: number; title: string; type: string; durationSec: number | null; steps?: boolean }[]
      sections?: RoadmapSection[] // chỉ có mục LESSON
    }[]
  }[]
  products: { id: number; name: string; priceVnd: number; accessDays: number }[]
}

export interface CourseCardData {
  courseId: number
  slug: string
  title: string
  bandFrom: number | null
  bandTo: number | null
  trialLessonCount: number
  priceFromVnd: number | null
}

// D-229: LOW_BAND = kiểm tra đầu vào đo được band thấp; WANTS_TO_IMPROVE = học viên chọn ở Q&A.
export interface SkillNeed {
  skill: string
  reason: 'LOW_BAND' | 'WANTS_TO_IMPROVE'
  band: number
}

// comprehensive: chưa có khóa luyện riêng kỹ năng nên gợi khóa toàn diện ở band của kỹ năng.
export interface SkillCourse {
  course: CourseCardData
  comprehensive: boolean
  needs: SkillNeed[]
}

export interface Suggestions {
  basis: 'PLACEMENT' | 'SELF_LEVEL' | 'NONE'
  currentBand: number | null
  targetBand: number | null
  primary: CourseCardData | null
  path: CourseCardData[]
  skillCourses?: SkillCourse[] // máy chủ cũ chưa trả thì coi như rỗng
}

export interface Progress {
  completedLessons: number
  totalLessons: number
  percent: number
}
