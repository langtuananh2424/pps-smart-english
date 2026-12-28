import { buildParts } from '../ielts/parts'
import type { Section } from '../ielts/types'
import { isAnswerable, isAnswered } from '../practice/questions/registry'
import type { Answers, Bank } from '../practice/types'
import type { PlacementGroup, PlacementQuestion, Started } from './types'

export interface SkillPart {
  key: string
  skill: string
  no: number // đếm lại từ 1 ở mỗi kỹ năng
  first: number // chỉ số (từ 0) chạy liên tục cả đề
  questions: PlacementQuestion[]
  sections: Section[]
  group?: PlacementGroup
}

// Part theo kỹ năng (D-261): dùng lại cách chia của khung IELTS rồi tách Part lẫn kỹ năng, không mất câu.
export function buildSkillParts(started: Started): SkillPart[] {
  const { parts } = buildParts({ questions: started.questions, groups: started.groups ?? [] } as unknown as Bank)
  const skills = [...new Set(started.questions.map((q) => q.skill))]
  const out: SkillPart[] = []
  let first = 0
  for (const skill of skills) {
    let no = 0
    for (const part of parts) {
      const sections: Section[] = []
      let at = first
      for (const s of part.sections) {
        const questions = s.questions.filter((q) => (q as PlacementQuestion).skill === skill)
        if (!questions.length) continue
        sections.push({ group: s.group, questions, first: at })
        at += questions.length
      }
      if (!sections.length) continue
      out.push({ key: `${part.key}:${skill}`, skill, no: ++no, first, sections, group: part.group, questions: sections.flatMap((s) => s.questions) as PlacementQuestion[] })
      first = at
    }
  }
  return out
}

// Câu còn trống của một Part, n là số câu hiện trên màn.
export const missingIn = (part: SkillPart, answers: Answers) =>
  part.questions.map((q, i) => ({ q, n: part.first + i + 1 })).filter(({ q }) => isAnswerable(q.type) && !isAnswered(q.type, answers[q.id]))
