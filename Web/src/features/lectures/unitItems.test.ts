import type { RoadmapSection } from '../home/types'
import { itemHref, nextItem, unitGroups, unitItems } from './unitItems'

const L = (id: number) => ({ kind: 'LESSON' as const, id })
const B = (id: number) => ({ kind: 'BANK' as const, id })
const section = (id: number | null, title: string | null, items: RoadmapSection['items']): RoadmapSection => ({ id, title, skill: null, items })

describe('ghép unit thành nhóm mục', () => {
  test('không chia phần: một nhóm, bài giảng rồi bài tập; thiếu sections coi như rỗng', () => {
    const t = { lessons: [{ id: 1 }, { id: 2 }], banks: [{ id: 7 }, { id: 8 }] }
    expect(unitGroups(t)).toEqual([{ id: null, title: null, skill: null, items: [L(1), L(2), B(7), B(8)] }])
    expect(unitGroups({ ...t, sections: [] })).toEqual(unitGroups(t))
    expect(unitGroups({ lessons: [], banks: [] })).toEqual([])
  })

  test('có phần: giữ thứ tự xen kẽ, bỏ mục trỏ id không có và phần rỗng', () => {
    const t = {
      lessons: [{ id: 1 }, { id: 2 }],
      banks: [{ id: 7 }],
      sections: [section(10, 'Từ vựng', [L(1), B(7), L(99)]), section(11, 'Trống', [B(99)]), section(null, null, [L(2)])],
    }
    expect(unitGroups(t).map((g) => g.title)).toEqual(['Từ vựng', null])
    expect(unitItems(t)).toEqual([L(1), B(7), L(2)])
  })

  test('khách: catalog không có banks vẫn ghép được', () => {
    expect(unitItems({ lessons: [{ id: 1 }], sections: [section(1, 'A', [L(1)])] })).toEqual([L(1)])
  })
})

describe('mục kế tiếp', () => {
  const items = [L(1), B(7), L(2), B(8)]
  test('xen kẽ bài giảng và bài tập', () => {
    expect(nextItem(items, L(1))).toEqual(B(7))
    expect(nextItem(items, B(7))).toEqual(L(2))
    expect(nextItem(items, L(2))).toEqual(B(8))
  })
  test('mục cuối hoặc không thuộc unit thì null', () => {
    expect(nextItem(items, B(8))).toBeNull()
    expect(nextItem(items, B(99))).toBeNull()
    expect(nextItem(items, { kind: 'BANK', id: 1 })).toBeNull() // cùng id khác loại
  })
})

describe('link mục', () => {
  const t = { lessons: [{ id: 1 }, { id: 2 }], banks: [{ id: 7 }, { id: 8 }], sections: [section(1, 'A', [B(7), L(1), B(8), L(2)])] }
  test('bài tập mở trong bài giảng gần nhất đứng trước, chưa có bài đứng trước thì bài đầu unit', () => {
    expect(itemHref(t, B(8), 5, 9)).toBe('/bai-giang/1?baiTap=8')
    expect(itemHref(t, B(7), 5, 9)).toBe('/bai-giang/1?baiTap=7')
    expect(itemHref(t, L(2), 5, 9)).toBe('/bai-giang/2')
  })
  test('unit không có bài giảng: màn /bai-tap kèm ngữ cảnh khóa và unit', () => {
    expect(itemHref({ lessons: [], banks: [{ id: 7 }] }, B(7), 5, 9)).toBe('/bai-tap/7?khoa=5&unit=9')
  })
})
