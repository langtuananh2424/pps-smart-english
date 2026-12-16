import { describeAnswer } from '../../../practice/describe'
import type { GroupLayout, Question, QuestionMedia } from '../../../practice/types'
import type { GroupView, QuestionDetail } from './types'

// Thứ tự câu giống QuestionList: sortOrder rồi id.
export const orderQuestions = (qs: QuestionDetail[]) => [...qs].sort((a, b) => a.sortOrder - b.sortOrder || a.id - b.id)

// Câu đã lưu (admin) sang dạng câu của học viên; không mang đáp án đúng (chỉ có trong answerKey/isCorrect).
export const toQuestion = (q: QuestionDetail): Question => ({
  id: q.id,
  type: q.type,
  variant: q.variant,
  instruction: q.instruction ?? undefined,
  prompt: q.prompt,
  payload: q.payload ?? {},
  groupId: q.groupId,
  promptHtml: q.promptHtml,
  media: q.media as QuestionMedia[],
  choices: q.choices.map((c) => ({ id: c.id, label: c.label, content: c.content, contentHtml: c.contentHtml })),
})

export const layoutOf = (g: GroupView): GroupLayout | null => (g.layout ?? null) as GroupLayout | null

// Một Ex.: nhóm cấp trên (kèm nhóm con nếu là Phần) hoặc một nhóm con đứng riêng (part là Phần chứa nó).
export interface Unit {
  group: GroupView
  part?: GroupView
  kids: GroupView[]
}

const countOf = (g: GroupView, groups: GroupView[], questions: QuestionDetail[]) =>
  [g, ...groups.filter((c) => c.partId === g.id)].reduce((n, x) => n + questions.filter((q) => q.groupId === x.id).length, 0)

// Nhóm cấp trên có ít nhất một câu (tính cả nhóm con), theo thứ tự danh sách.
export const previewRoots = (groups: GroupView[], questions: QuestionDetail[]) =>
  groups.filter((g) => g.partId == null && countOf(g, groups, questions) > 0)

export const hasPreview = (g: GroupView, groups: GroupView[], questions: QuestionDetail[]) => countOf(g, groups, questions) > 0

export function unitOf(groups: GroupView[], id: number): Unit | null {
  const group = groups.find((g) => g.id === id)
  if (!group) return null
  if (group.partId != null) return { group, part: groups.find((g) => g.id === group.partId), kids: [] }
  return { group, kids: groups.filter((c) => c.partId === group.id) }
}

export const NO_KEY = 'AI chấm, không có đáp án mẫu'
const AI_TYPES = new Set(['WRITING', 'SPEAKING', 'SPEAKING_REFLEX'])

// Đáp án đúng dạng chữ từ dữ liệu đã lưu; null = chưa nhập đáp án.
export function answerText(d: QuestionDetail, q: Question, layout: GroupLayout | null, elementName: (code: string) => string): string | null {
  if (AI_TYPES.has(d.type)) return NO_KEY
  const correct = d.choices.filter((c) => c.isCorrect).map((c) => c.id)
  if (d.type === 'CHOICE_ONE') return correct.length ? describeAnswer(q, { choiceId: correct[0] }, elementName, layout) : null
  if (d.type === 'CHOICE_MANY') return correct.length ? describeAnswer(q, { choiceIds: correct }, elementName, layout) : null
  if (d.type === 'REWRITE') {
    const accepted = (d.answerKey?.accepted ?? []) as string[]
    return accepted.length ? accepted.join(' / ') : NO_KEY
  }
  return describeAnswer(q, d.answerKey, elementName, layout) || null
}
