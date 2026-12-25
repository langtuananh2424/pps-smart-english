import type { Answer, Content, LessonStepsData, Question, QuestionKind, QuestionState, StepsGateway, StepType } from '../../../lessonSteps/types'

export interface DraftStep {
  key: string // khóa React, không gửi lên
  id?: number
  type: StepType
  content: Content
  complete?: boolean // máy chủ đánh giá ở lần lưu gần nhất; sửa thì bỏ
}

// Id ngẫu nhiên để thứ tự id không lộ đáp án câu sắp xếp.
export const newId = () => Math.random().toString(36).slice(2, 9)

export const KINDS: Record<StepType, QuestionKind[]> = {
  SCENARIO: ['CHOICE_ONE', 'FILL_BLANK'],
  PATTERN_HUNT: ['SELECT_TOKENS'],
  GROUP_SORT: ['GROUP_SORT'],
  RULE: ['FILL_BLANK'],
  ERROR_CORRECTION: ['ERROR_CORRECTION'],
  QUICK_PRACTICE: ['CHOICE_ONE', 'FILL_BLANK', 'ORDERING'],
  REAL_USE: ['PERSONAL'],
  RECAP: [],
  BILINGUAL_READING: [],
}

export const newQuestion = (kind: QuestionKind): Question => ({ id: newId(), kind, prompt: '', options: [], answer: null })

export function newStep(type: StepType): DraftStep {
  const content: Content = {}
  if (type === 'SCENARIO' || type === 'BILINGUAL_READING') content.lines = [{ text: '' }]
  if (type === 'GROUP_SORT') content.groups = [{ id: newId(), text: '' }, { id: newId(), text: '' }]
  if (type !== 'RULE' && KINDS[type].length) content.questions = [newQuestion(KINDS[type][0])]
  return { key: newId(), type, content }
}

export const duplicateStep = (s: DraftStep): DraftStep => ({ key: newId(), type: s.type, content: structuredClone(s.content) })

const norm = (s: string) => s.replace(/[’‘]/g, "'").toLowerCase().replace(/\s+/g, ' ').trim().replace(/[ .,!?;:]+$/, '')
const list = (a: Answer | null | undefined) => (Array.isArray(a) ? a : [])

// Xem trước chấm tại chỗ, theo cùng luật với máy chủ (StepAnswers).
export function grade(q: Question, answer: Answer): boolean | null {
  const key = q.answer
  if (q.kind === 'PERSONAL') return null
  if (key == null) return false
  const text = (id: string) => q.options?.find((o) => o.id === id)?.text ?? ''
  if (q.kind === 'FILL_BLANK') return list(key).some((k) => norm(k) === norm(answer as string))
  if (q.kind === 'ORDERING') return norm(list(answer).map(text).join(' ')) === norm(list(key).map(text).join(' '))
  if (q.kind === 'SELECT_TOKENS') return [...list(answer)].sort().join() === [...list(key)].sort().join()
  if (q.kind === 'ERROR_CORRECTION') {
    const k = key as { token: string; replacements?: string[] }
    const a = answer as { token: string; replacement?: string }
    return a.token === k.token && (k.replacements ?? []).some((r) => norm(r) === norm(a.replacement ?? ''))
  }
  return key === answer
}

const byHash = (s: string) => [...s].reduce((h, c) => (h * 31 + c.charCodeAt(0)) | 0, 0)

export function previewData(steps: DraftStep[], audioUrls: Record<string, string>, objective: string | null, minutes: number | null): LessonStepsData {
  const url = (id?: number | null) => (id ? (audioUrls[id] ?? null) : null)
  return {
    lessonId: 0,
    version: 0,
    objective,
    estimatedMinutes: minutes,
    completed: false,
    steps: steps.map((s, i) => ({
      id: i + 1,
      type: s.type,
      version: 0,
      state: { passed: false, questions: {} },
      content: {
        ...s.content,
        lines: s.content.lines?.map((l) => ({ ...l, audioUrl: url(l.audioId) })),
        questions: s.content.questions?.map((q) => ({
          id: q.id,
          kind: q.kind,
          prompt: q.prompt,
          options: q.kind === 'ORDERING' ? [...(q.options ?? [])].sort((a, b) => byHash(q.id + a.text) - byHash(q.id + b.text)) : q.options,
          audioUrl: url(q.audioId),
          requiresAudio: !!q.audioId,
        })),
      },
    })),
  }
}

export function previewGateway(steps: DraftStep[]): StepsGateway {
  return {
    check: async (stepId, questionId, answer, tries): Promise<QuestionState> => {
      const q = steps[stepId - 1].content.questions!.find((x) => x.id === questionId)!
      const correct = grade(q, answer)
      return {
        tries,
        correct,
        answer,
        hint: correct === false && tries === 1 ? q.hint : null,
        solution: correct === false && tries >= 2 ? q.answer : null,
        explanation: correct !== false || tries >= 2 ? q.explanation : null,
      }
    },
    pass: async () => {},
    complete: async () => {},
  }
}
