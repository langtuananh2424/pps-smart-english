import type { LessonStepsData, StepState } from './types'

// Bản sao phần đã làm trên máy: mất mạng hoặc tải lại không mất (FR-LMS-05).
type Saved = Record<string, StepState & { v: number }>

const key = (owner: string, lessonId: number) => `lesson-steps:${owner}:${lessonId}`

export function saveLocal(owner: string, lessonId: number, data: LessonStepsData['steps'], states: Record<number, StepState>) {
  const out: Saved = {}
  for (const s of data) out[s.id] = { v: s.version, ...states[s.id] }
  try {
    localStorage.setItem(key(owner, lessonId), JSON.stringify(out))
  } catch {
    /* bị chặn hoặc đầy: máy chủ vẫn lưu phần đã gửi */
  }
}

// Gộp với máy chủ: câu nào làm nhiều lượt hơn thì giữ, bước đã đổi nội dung thì bỏ bản trên máy.
export function loadStates(owner: string, data: LessonStepsData): Record<number, StepState> {
  let local: Saved = {}
  try {
    local = JSON.parse(localStorage.getItem(key(owner, data.lessonId)) ?? '{}') as Saved
  } catch {
    /* bản lưu hỏng thì dùng máy chủ */
  }
  const states: Record<number, StepState> = {}
  for (const s of data.steps) {
    const mine = local[s.id]?.v === s.version ? local[s.id] : undefined
    const questions = { ...s.state.questions }
    for (const [id, q] of Object.entries(mine?.questions ?? {})) {
      if (!questions[id] || q.tries > questions[id].tries) questions[id] = q
    }
    states[s.id] = { passed: s.state.passed || !!mine?.passed, questions }
  }
  return states
}
