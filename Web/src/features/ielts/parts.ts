import type { Bank, BankGroup, Question } from '../practice/types'
import { isAiType, isReflexType } from '../exercises/format'
import { hasVideoQuiz } from '../practice/video/quizQuestions'
import type { Part, Section } from './types'

// D-161: bộ thuộc khóa có cờ "Khóa IELTS" mở khung thi (kỹ năng theo topic); bộ video/phản xạ giữ Player riêng.
// Điều kiện nhận biết bộ IELTS nằm MỘT chỗ này.
export const isIeltsBank = (b: Pick<Bank, 'skill' | 'ielts' | 'groups'> & { questions?: Pick<Question, 'type' | 'variant' | 'groupId'>[] }) =>
  b.ielts === true
  && (b.skill === 'READING' || b.skill === 'LISTENING' || b.skill === 'WRITING' || b.skill === 'SPEAKING')
  && !hasVideoQuiz(b.questions ?? [], b.groups)
  && !(b.questions ?? []).some((q) => isReflexType(q.type, q.variant))

// Khung Viết/Nói (FR-EX-05): suy từ loại câu, không đọc lại kỹ năng. null = khung đọc/nghe.
export const aiStageOf = (b: Pick<Bank, 'questions'>): 'WRITING' | 'SPEAKING' | null => {
  const ts = b.questions.map((q) => q.type)
  if (ts.length && ts.every((t) => t === 'WRITING')) return 'WRITING'
  return ts.length && ts.every((t) => isAiType(t)) ? 'SPEAKING' : null
}

// Khung Viết/Nói: mỗi câu là một task/câu độc lập, không chia theo nhóm.
export const flatParts = (bank: Bank): { parts: Part[]; ordered: Question[] } => ({ parts: [{ key: 'all', questions: bank.questions, sections: [{ questions: bank.questions, first: 0 }], first: 0 }], ordered: bank.questions })

// Chia câu theo Phần (nhóm cấp trên: đoạn đọc/audio) theo sortOrder; câu không thuộc nhóm nào gom thành một phần cuối.
// D-182: nhóm con (partId) nằm trong section của Phần; partId trỏ tới nhóm không tồn tại thì coi như cấp trên.
export function buildParts(bank: Bank): { parts: Part[]; ordered: Question[] } {
  const groups = [...(bank.groups ?? [])].sort((a, b) => a.sortOrder - b.sortOrder || a.id - b.id)
  const known = new Set(groups.map((g) => g.id))
  const byId = new Map(groups.map((g) => [g.id, g]))
  // Đi ngược partId tới cấp trên; dữ liệu lồng sâu hoặc vòng lặp thì về gốc gần nhất / chính nó để không mất câu.
  const rootOf = (g: BankGroup): number => {
    const seen = new Set([g.id])
    let cur = g
    while (cur.partId != null && byId.has(cur.partId)) {
      if (seen.has(cur.partId)) return g.id
      seen.add(cur.partId)
      cur = byId.get(cur.partId)!
    }
    return cur.id
  }
  const isTop = (g: BankGroup) => rootOf(g) === g.id
  const parts: Part[] = []
  let first = 0
  const push = (key: string, secs: { group?: BankGroup; questions: Question[] }[], group?: BankGroup) => {
    const sections: Section[] = []
    let at = first
    for (const s of secs) {
      if (s.questions.length === 0) continue
      sections.push({ ...s, first: at })
      at += s.questions.length
    }
    if (sections.length === 0) return
    parts.push({ key, group, sections, questions: sections.flatMap((s) => s.questions), first })
    first = at
  }
  for (const g of groups.filter(isTop)) {
    const subs = groups.filter((c) => c.id !== g.id && rootOf(c) === g.id)
    push(`g${g.id}`, [g, ...subs].map((x) => ({ group: x, questions: bank.questions.filter((q) => q.groupId === x.id) })), g)
  }
  push('rest', [{ questions: bank.questions.filter((q) => q.groupId == null || !known.has(q.groupId)) }])
  return { parts, ordered: parts.flatMap((p) => p.questions) }
}

// Tên kỹ năng trên giao diện (không in mã enum thô).
export const skillTitle: Record<string, string> = { READING: 'Reading', LISTENING: 'Listening', WRITING: 'Writing', SPEAKING: 'Speaking' }

export const partLabel = (skill: Bank['skill'], n: number) => `${skill === 'LISTENING' ? 'Part' : 'Passage'} ${n}`

export type NavState = 'answered' | 'flagged' | 'empty'
// Đánh dấu xem lại ưu tiên hơn đã trả lời (Figma 00.02: Đã trả lời / Xem lại / Chưa trả lời).
export const navState = (answered: boolean, flagged: boolean): NavState => (flagged ? 'flagged' : answered ? 'answered' : 'empty')
