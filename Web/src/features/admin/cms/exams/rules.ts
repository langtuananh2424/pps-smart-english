import { CEFR_LEVELS, type Level } from '../../../placement/types'
import { SKILLS, type BandRule, type BankQuestion, type LevelRule } from './api'

export interface RuleRow {
  skill: string
  minPercent: string
  band: string
}

// Kiểm phía client cho bảng quy đổi (BE kiểm lại): 0..100, band 0..9 bước 0,5, không trùng (kỹ năng, minPercent).
export function validateRules(rows: RuleRow[]): { rules: BandRule[]; errors: string[] } {
  const errors: string[] = []
  const seen = new Set<string>()
  const rules: BandRule[] = []
  rows.forEach((r, i) => {
    const at = `Dòng ${i + 1}`
    const min = Number(r.minPercent)
    const band = Number(r.band.replace(',', '.'))
    if (!SKILLS.includes(r.skill as (typeof SKILLS)[number])) errors.push(`${at}: kỹ năng không hợp lệ`)
    if (r.minPercent.trim() === '' || !Number.isInteger(min) || min < 0 || min > 100) errors.push(`${at}: % đúng tối thiểu phải là số nguyên từ 0 đến 100`)
    if (r.band.trim() === '' || !(band >= 0 && band <= 9) || (band * 2) % 1 !== 0) errors.push(`${at}: band từ 0 đến 9, bước 0,5`)
    const key = `${r.skill}:${min}`
    if (seen.has(key)) errors.push(`${at}: trùng mốc ${r.skill} ${min}%`)
    seen.add(key)
    rules.push({ skill: r.skill, minPercent: min, band })
  })
  return { rules, errors }
}

export interface LevelRow {
  skill: string
  minPercent: string
  level: Level | ''
}

export function validateLevelRules(rows: LevelRow[]): { rules: LevelRule[]; error: string } {
  const rules: LevelRule[] = []
  for (const row of rows) {
    const minPercent = Number(row.minPercent)
    if (row.minPercent.trim() === '' || !Number.isInteger(minPercent) || minPercent < 0 || minPercent > 100) {
      return { rules: [], error: 'Mốc % là số nguyên từ 0 đến 100.' }
    }
    if (!row.level) return { rules: [], error: 'Mỗi dòng cần chọn trình độ.' }
    if (rules.some((r) => r.skill === row.skill && r.minPercent === minPercent)) {
      return { rules: [], error: 'Mỗi kỹ năng không được có hai dòng cùng mốc %.' }
    }
    rules.push({ skill: row.skill, minPercent, level: row.level })
  }
  for (const skill of new Set(rules.map((r) => r.skill))) {
    const sorted = rules.filter((r) => r.skill === skill).sort((a, b) => a.minPercent - b.minPercent)
    if (sorted.some((r, i) => i > 0 && CEFR_LEVELS.indexOf(r.level) < CEFR_LEVELS.indexOf(sorted[i - 1].level))) {
      return { rules: [], error: 'Trình độ không được giảm khi % tăng.' }
    }
  }
  return { rules, error: '' }
}

export const isManual = (q: BankQuestion) => q.skill === 'WRITING' || q.skill === 'SPEAKING'

// Kỹ năng của đề không có dòng nào trong các bảng.
export function missingSkills(questions: BankQuestion[], rules: { skill: string }[]): string[] {
  const have = new Set(rules.map((r) => r.skill))
  return [...new Set(questions.map((q) => q.skill))].filter((s) => !have.has(s))
}

// Kiểm phía client vì chưa có API xem trước điều kiện xuất bản.
export function publishBlockers(count: number, needsBand: boolean, questions: BankQuestion[], rules: BandRule[], levelRules: LevelRule[] = [], cefrRules: LevelRule[] = []): string[] {
  const out: string[] = []
  if (count < 1) out.push('Cần ít nhất 1 câu hỏi trước khi xuất bản.')
  if (needsBand) {
    // D-262: Viết, Nói do giáo viên chấm band, không đòi bảng quy đổi.
    for (const s of missingSkills(questions.filter((q) => !isManual(q)), rules)) out.push(`Thiếu bảng quy đổi band cho kỹ năng ${s}.`)
  }
  // D-268: đề có bảng riêng thì mọi kỹ năng, kể cả Viết, Nói, phải có ở bảng riêng hoặc bảng chung.
  if (levelRules.length > 0) {
    for (const s of missingSkills(questions, [...levelRules, ...cefrRules])) out.push(`Thiếu bảng quy đổi trình độ cho kỹ năng ${s}.`)
  }
  return out
}
