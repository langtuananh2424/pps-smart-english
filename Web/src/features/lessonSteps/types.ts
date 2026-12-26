// FR-LMS-05: nội dung bước. Học viên nhận bản không có đáp án (answer, hint, explanation).
export const STEP_TYPES = ['SCENARIO', 'PATTERN_HUNT', 'GROUP_SORT', 'RULE', 'ERROR_CORRECTION', 'QUICK_PRACTICE', 'REAL_USE', 'RECAP', 'BILINGUAL_READING'] as const
export type StepType = (typeof STEP_TYPES)[number]
export const stepLabel: Record<StepType, string> = {
  SCENARIO: 'Tình huống',
  PATTERN_HUNT: 'Săn mẫu',
  GROUP_SORT: 'Xếp nhóm',
  RULE: 'Quy tắc',
  ERROR_CORRECTION: 'Sửa lỗi',
  QUICK_PRACTICE: 'Luyện nhanh',
  REAL_USE: 'Dùng thật',
  RECAP: 'Ghi nhớ',
  BILINGUAL_READING: 'Đọc song ngữ',
}
export type QuestionKind = 'CHOICE_ONE' | 'FILL_BLANK' | 'ORDERING' | 'SELECT_TOKENS' | 'GROUP_SORT' | 'ERROR_CORRECTION' | 'PERSONAL'

// Theo kiểu câu: chuỗi (chọn một, điền, nhóm, tự viết), mảng id (sắp xếp, chạm từ), {token, replacement(s)} (sửa lỗi).
export type Answer = string | string[] | { token: string; replacement?: string; replacements?: string[] }

export interface Option { id: string; text: string }
export interface Example { subject: string; sentence: string; example?: string | null }
export interface Cell { text?: string | null; questionId?: string | null }

export interface Line { text: string; translation?: string | null; vocabulary?: Option[]; audioId?: number | null; audioUrl?: string | null }
export interface Question {
  id: string
  kind: QuestionKind
  prompt: string
  options?: Option[]
  audioId?: number | null
  audioUrl?: string | null
  requiresAudio?: boolean
  answer?: Answer | null
  hint?: string | null
  explanation?: string | null
}
export interface Content {
  title?: string | null
  lines?: Line[]
  tokens?: Option[]
  groups?: Option[]
  examples?: Example[]
  table?: Cell[][]
  cards?: string[]
  questions?: Question[]
}

export interface QuestionState {
  tries: number
  correct?: boolean | null
  skipped?: boolean
  answer?: Answer | null
  hint?: string | null
  solution?: Answer | null
  explanation?: string | null
}
export interface StepState { passed: boolean; questions: Record<string, QuestionState> }
export interface Step { id: number; type: StepType; version: number; content: Content; state: StepState }
export interface LessonStepsData { lessonId: number; version: number; estimatedMinutes: number | null; objective: string | null; completed: boolean; steps: Step[] }

// Strategy: máy chủ (học viên, khách) hoặc chấm tại chỗ (xem trước trong CMS).
export interface StepsGateway {
  check: (stepId: number, questionId: string, answer: Answer, tries: number) => Promise<QuestionState>
  pass: (stepId: number) => Promise<void>
  complete: () => Promise<void>
}

export const isDone = (s: QuestionState | undefined) => !!s && (s.skipped === true || s.tries >= 2 || s.correct === true || (s.tries > 0 && s.correct == null))

// Đáp án dạng chữ để hiện trong bong bóng Cam.
export function solutionText(content: Content, q: Question, solution: Answer): string {
  const name = (list: Option[] | undefined, id: string) => list?.find((o) => o.id === id)?.text ?? id
  if (q.kind === 'FILL_BLANK') return (solution as string[]).join(' / ')
  if (q.kind === 'CHOICE_ONE') return name(q.options, solution as string)
  if (q.kind === 'GROUP_SORT') return name(content.groups, solution as string)
  if (q.kind === 'ORDERING') return (solution as string[]).map((id) => name(q.options, id)).join(' ')
  if (q.kind === 'SELECT_TOKENS') return (solution as string[]).map((id) => name(content.tokens, id)).join(', ')
  if (q.kind === 'ERROR_CORRECTION') {
    const s = solution as { token: string; replacements?: string[] }
    return `${name(q.options, s.token)} → ${(s.replacements ?? []).join(' / ')}`
  }
  return ''
}
