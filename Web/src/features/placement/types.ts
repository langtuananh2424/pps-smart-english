import type { Answers, BankGroup, Question } from '../practice/types'

// Khớp PlacementDtos của backend (FR-TEST-01/02). Đề không kèm đáp án đúng.
export interface PlacementQuestion extends Question {
  skill: string
}
export type PlacementGroup = BankGroup & { audioUrl?: string }
export type PlacementKind = 'IELTS' | 'CEFR'
export const CEFR_LEVELS = ['PRE_A1', 'A1', 'A2', 'B1', 'B2', 'C1', 'C2'] as const
export type Level = (typeof CEFR_LEVELS)[number]
export interface PlacementTest {
  id: number
  kind: PlacementKind
  title: string
  questionCount: number
  timeLimitSec: number
  questionsBySkill: Partial<Record<string, number>>
}
export interface Started {
  attemptId: number
  live?: false // máy chủ luôn gửi; vắng ở lượt lưu trên máy từ bản cũ
  guestToken?: string
  title: string
  startedAt: string
  deadlineAt: string
  timeLimitSec: number
  remainingSec: number
  draftAnswers?: { questionId: number; answer: Record<string, unknown> }[]
  questions: PlacementQuestion[]
  groups?: PlacementGroup[] // vắng ở lượt lưu trên máy trước khi có phần Nghe
  listenLimit?: number | null // ca thi đặt số lần nghe (D-265); vắng = nghe tự do
}
export interface SkillResult { correct: number; total: number; percent: number; band: number | null; level: Level | null }
// IELTS có band; CEFR có percent, level trống khi chưa có bảng quy đổi (D-268).
export interface ManualSkill { band: number | null; percent: number | null; level: Level | null; comment: string | null }
export interface CourseRef { courseId: number; slug: string; title: string }
export interface PlacementResult {
  attemptId: number
  testId: number
  testTitle: string
  kind: PlacementKind
  submittedAt: string
  skills: Record<string, SkillResult>
  overallBand: number | null
  overallLevel: Level | null
  recommendedCourse: CourseRef | null
  pendingSkills?: string[] // kỹ năng chưa có band; khác rỗng thì chưa có band tổng
  manualSkills?: Record<string, ManualSkill>
  partial?: boolean // ca chỉ thi một số kỹ năng: không có band tổng, trình độ chung (D-269)
}
export interface MyPlacement { result: PlacementResult | null; results: PlacementResult[] }
export interface Submitted { submitted: boolean; result?: PlacementResult; state?: Attempt } // state: nộp một phần của lượt làm bằng link
export interface Attempt { status: 'IN_PROGRESS' | 'SUBMITTED'; remainingSec: number; result?: PlacementResult; live?: Live }

// D-263: lượt làm bằng link đi từng phần theo thứ tự của ca (đặc tả 17.5).
export type Stage = 'READY' | 'RUNNING' | 'SPEAKING' | 'GRADING' | 'DONE'
export interface LiveStep { skill: string; status: 'DONE' | 'CURRENT' | 'TODO'; timeLimitSec: number | null }
export interface Live {
  stage: Stage
  code: string
  steps: LiveStep[]
  remainingSec: number | null
  canDefer: boolean
  speaking: { roomUrl: string | null } | null // phần Nói đang tới lượt, hoặc đã xong mà chưa có band
  serverNow: string
  refreshSec: number
  listenLimit?: number | null // 0 = không giới hạn; vắng = nghe tự do
}
// remaining null = không giới hạn; used 0 = chưa nghe lần nào, tự phát; active: có lần nghe đang dở, nghe tiếp từ positionMs.
export interface ListenState { limit: number; remaining: number | null; used: number; positionMs: number; active: boolean }
export interface ListenGrant { url: string; limit: number; remaining: number | null; positionMs: number }
export interface LinkStep { skill: string; questionCount: number; timeLimitSec: number | null }
export interface LinkInfo { testId: number; title: string; kind: PlacementKind; sessionName: string; steps: LinkStep[] }
// Bắt đầu bằng link: chưa kèm đề, đề đi theo từng phần.
export interface LinkStarted { attemptId: number; guestToken?: string; live: true }
export interface StepPaper {
  skill: string
  deadlineAt: string
  remainingSec: number
  timeLimitSec: number
  listenLimit?: number | null
  questions: PlacementQuestion[]
  groups?: PlacementGroup[]
  draft?: ({ questionId: number; answer: Record<string, unknown> } | { questionId: number; text: string })[]
}
export type Texts = Record<number, string>
export interface SpeakingSet { questions: PlacementQuestion[]; groups?: PlacementGroup[] }
export interface Contact { fullName: string; phone: string }
// Đủ để đọc lại một lượt: khách dùng token, học viên dùng Bearer.
export type AttemptRef = Pick<Saved, 'attemptId' | 'guestToken'>

// Bản lưu trong localStorage (D-89). Khách giữ guestToken để tiếp tục lượt khi tải lại trang.
// submitted: true chỉ còn ở bản lưu của phiên bản trước (khách chờ đăng nhập), nay đọc kết quả bằng token.
export interface Saved {
  attemptId: number
  guestToken?: string
  userId?: number // lượt của học viên: chỉ đúng người đó được làm tiếp trên máy dùng chung
  submitted: boolean
  started?: Started
  answers: Answers
  // Mốc hết giờ theo đồng hồ máy, suy từ remainingSec của server để không phụ thuộc lệch giờ.
  deadlineMs: number
}
