import { describe, expect, it } from 'vitest'
import catalog from './questionTypes.generated.json'
import { FAMILIES, QUESTION_TYPE_CODES, TYPES, cmsLabelOf, familyOf, importTemplateTypes, isAutoGraded, labelOf, pasteTypes } from './questionTypes'

describe('questionTypes (D-193)', () => {
  it('union khai báo khớp tệp JSON của backend', () => {
    expect([...QUESTION_TYPE_CODES].sort()).toEqual(catalog.types.map((t) => t.code).sort())
    expect(FAMILIES.map((f) => f.code)).toEqual(catalog.families.map((f) => f.code))
  })

  it('mọi dạng có nhãn và thuộc một nhóm hợp lệ', () => {
    const codes = new Set(FAMILIES.map((f) => f.code as string))
    for (const t of TYPES) {
      expect(labelOf(t.code)).toBe(t.label)
      expect(t.label).not.toBe('')
      expect(codes.has(familyOf(t.code) as string)).toBe(true)
    }
  })

  it('CMS kèm tên IELTS gốc khi khác nhãn', () => {
    expect(cmsLabelOf('IELTS_MATCH_HEADINGS')).toBe('Nối tiêu đề với đoạn (Matching headings)')
    expect(cmsLabelOf('IELTS_TFNG')).toBe('True / False / Not Given')
    expect(cmsLabelOf('MCQ')).toBe('Trắc nghiệm một đáp án')
  })

  it('mã lạ giữ nguyên mã, cờ tự chấm và danh sách mẫu', () => {
    expect(labelOf('NEW_TYPE')).toBe('NEW_TYPE')
    expect(isAutoGraded('WRITING')).toBe(false)
    expect(isAutoGraded('MCQ')).toBe(true)
    expect(pasteTypes().map((t) => t.code)).toContain('GRAMMAR_BUILD')
    expect(importTemplateTypes().length).toBeGreaterThan(0)
  })
})
