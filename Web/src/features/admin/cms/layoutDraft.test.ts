import type { TopicLayout } from './api'
import { addSection, applyTemplate, fromLayout, isDirty, locate, moveItem, removeSection, shiftItem, shiftSection, titleErrors, toBody, updateSection } from './layoutDraft'

const L = (id: number) => ({ kind: 'LESSON' as const, id })
const B = (id: number) => ({ kind: 'BANK' as const, id })
const layout: TopicLayout = {
  version: 3,
  sections: [
    { id: 10, title: 'Từ vựng', skill: 'VOCABULARY', items: [L(1), B(7)] },
    { id: 11, title: 'Nghe', skill: 'LISTENING', items: [L(2)] },
  ],
  unsectioned: [B(9)],
}
const titles = (d: ReturnType<typeof fromLayout>) => d.sections.map((s) => s.title)

describe('bản nháp bố cục', () => {
  test('đọc từ bố cục rồi dựng body y nguyên, kèm version', () => {
    const d = fromLayout(layout)
    expect(toBody(d, 3)).toEqual(layout)
    expect(isDirty(d, layout)).toBe(false)
  })

  test('chuyển mục: sang phần khác (cuối phần), sang Chưa xếp phần, không đổi gì thì giữ nguyên', () => {
    const d = fromLayout(layout)
    const moved = moveItem(d, L(1), 's11')
    expect(moved.sections[0].items).toEqual([B(7)])
    expect(moved.sections[1].items).toEqual([L(2), L(1)])
    expect(moveItem(moved, B(7), null).unsectioned).toEqual([B(9), B(7)])
    expect(moveItem(d, L(1), 's10')).toBe(d)
    expect(locate(moved, L(1))).toBe('s11')
    expect(locate(moved, B(9))).toBeNull()
    expect(isDirty(moved, layout)).toBe(true)
  })

  test('lên/xuống chỉ trong nhóm chứa nó, không vượt biên', () => {
    const d = fromLayout(layout)
    expect(shiftItem(d, L(1), 1).sections[0].items).toEqual([B(7), L(1)])
    expect(shiftItem(d, L(1), -1)).toEqual(d)
    expect(shiftItem(d, B(9), 1)).toEqual(d)
    expect(titles(shiftSection(d, 's10', 1))).toEqual(['Nghe', 'Từ vựng'])
    expect(titles(shiftSection(d, 's10', -1))).toEqual(['Từ vựng', 'Nghe'])
  })

  test('chỉ xóa được phần đã trống', () => {
    const d = fromLayout(layout)
    expect(removeSection(d, 's10')).toBe(d)
    const emptied = moveItem(moveItem(d, L(2), null), B(9), null)
    expect(titles(removeSection(emptied, 's11'))).toEqual(['Từ vựng'])
  })

  test('mẫu Toàn diện: sáu phần gắn kỹ năng, mục đang có dồn về Chưa xếp phần', () => {
    const d = applyTemplate(fromLayout(layout), 'FULL')
    expect(titles(d)).toEqual(['Từ vựng', 'Ngữ pháp', 'Nghe', 'Đọc', 'Viết', 'Nói'])
    expect(d.sections.map((s) => s.skill)).toEqual(['VOCABULARY', 'GRAMMAR', 'LISTENING', 'READING', 'WRITING', 'SPEAKING'])
    expect(d.sections.every((s) => s.id == null && s.items.length === 0)).toBe(true)
    expect(d.unsectioned).toEqual([L(1), B(7), L(2), B(9)])
  })

  test('mẫu Theo sách và Một kỹ năng (Từ vựng chỉ một phần)', () => {
    const book = applyTemplate(fromLayout(), 'BOOK')
    expect(titles(book)).toEqual(['Lesson 1', 'Lesson 2', 'Lesson 3', 'Lesson 4'])
    expect(book.sections.every((s) => s.skill === null)).toBe(true)
    expect(titles(applyTemplate(fromLayout(), 'SKILL', 'READING'))).toEqual(['Từ vựng', 'Đọc'])
    expect(titles(applyTemplate(fromLayout(), 'SKILL', 'VOCABULARY'))).toEqual(['Từ vựng'])
  })

  test('phần mới có khóa riêng; tên được cắt khoảng trắng khi dựng body; tên trống hoặc quá dài báo lỗi', () => {
    let d = addSection(addSection(fromLayout()), '  Mới  ')
    expect(new Set(d.sections.map((s) => s.key)).size).toBe(2)
    expect(Object.keys(titleErrors(d))).toEqual([d.sections[0].key])
    d = updateSection(d, d.sections[0].key, { title: 'x'.repeat(201) })
    expect(titleErrors(d)[d.sections[0].key]).toMatch(/200/)
    expect(toBody(d, 0).sections[1].title).toBe('Mới')
  })
})
