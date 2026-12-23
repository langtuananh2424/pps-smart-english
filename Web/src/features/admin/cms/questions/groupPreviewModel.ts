import { describeAnswer } from '../../../practice/describe'
import type { GroupLayout, Question, QuestionMedia } from '../../../practice/types'
import type { GroupView, QuestionDetail } from './types'

// Câu không thuộc bài nào gom vào một bài giả để vẫn xem được; id 0 không trùng id thật.
export const LOOSE_ID = 0
export function withLoose({ questions, groups }: { questions: QuestionDetail[]; groups: GroupView[] }) {
  const known = new Set(groups.map((g) => g.id))
  if (questions.every((q) => q.groupId != null && known.has(q.groupId))) return { questions, groups }
  const loose: GroupView = {
    id: LOOSE_ID, bankId: 0, sortOrder: 0, title: groups.length ? 'Câu không thuộc bài nào' : 'Tất cả câu', instruction: null, passageHtml: null,
    audioAssetId: null, audioDurationMs: null, transcriptHtml: null, videoAssetId: null, videoYoutubeId: null, layout: null, partId: null,
  }
  return { questions: questions.map((q) => (q.groupId != null && known.has(q.groupId) ? q : { ...q, groupId: LOOSE_ID })), groups: [...groups, loose] }
}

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

// "Ex. 3A: ...", "Bài 3b" là một phần của Ex. 3: name là tên chung "Ex. 3", letter là chữ của phần ('' nếu không có).
const EXERCISE = /^\s*((?:Ex\.?|Exercise|Bài)\s*\d+)([A-Z]?)(?![\p{L}\d])/iu
function exerciseOf(g: GroupView) {
  const m = EXERCISE.exec(g.title ?? '')
  return m && { name: m[1], letter: m[2].toUpperCase(), key: m[1].toLowerCase().replace(/[\s.]/g, '') }
}
// b nối tiếp a thành một bài: cùng số Ex. và b có chữ cái (Ex. 3 hoặc Ex. 3A rồi tới Ex. 3B).
const continues = (a: GroupView, b: GroupView) => {
  const [x, y] = [exerciseOf(a), exerciseOf(b)]
  return !!x && !!y && x.key === y.key && y.letter !== ''
}

// Một lần "Xem cả bài": một nhóm cấp trên, hoặc các nhóm liền nhau cùng số Ex. (3A, 3B); title chỉ có khi gộp.
export interface PreviewPage {
  title: string | null
  groups: GroupView[]
}

export function previewPages(groups: GroupView[], questions: QuestionDetail[]): PreviewPage[] {
  const pages: PreviewPage[] = []
  for (const g of previewRoots(groups, questions)) {
    const last = pages.at(-1)
    if (last && continues(last.groups[0], g)) {
      last.groups.push(g)
      last.title = exerciseOf(g)!.name
    } else pages.push({ title: null, groups: [g] })
  }
  return pages
}

// Tên phần kế tiếp nằm trong bài g: "Ex. 6" → "Ex. 6A", rồi "Ex. 6B"; bài không đặt tên kiểu sách thì tự gõ tên ('').
// null: không thêm phần được (g đã là một phần, hoặc là "Ex. 3A" đứng riêng của dữ liệu cũ).
export function nextPartTitle(groups: GroupView[], g: GroupView): string | null {
  if (g.partId != null) return null
  const ex = exerciseOf(g)
  if (ex?.letter) return null
  const kids = groups.filter((c) => c.partId === g.id)
  const letters = kids.map((c) => exerciseOf(c)?.letter ?? '').filter(Boolean).sort()
  if (!ex || (kids.length > 0 && letters.length === 0) || letters.at(-1) === 'Z') return ''
  return ex.name + (letters.length ? String.fromCharCode(letters.at(-1)!.charCodeAt(0) + 1) : 'A')
}

export const hasPreview = (g: GroupView, groups: GroupView[], questions: QuestionDetail[]) => countOf(g, groups, questions) > 0

export function unitOf(groups: GroupView[], id: number): Unit | null {
  const group = groups.find((g) => g.id === id)
  if (!group) return null
  if (group.partId != null) return { group, part: groups.find((g) => g.id === group.partId), kids: [] }
  return { group, kids: groups.filter((c) => c.partId === group.id) }
}

export const NO_KEY = 'AI chấm, không có đáp án mẫu'
const AI_TYPES = new Set(['WRITING', 'SPEAKING', 'SPEAKING_REFLEX', 'REFLEX_CLIP'])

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
