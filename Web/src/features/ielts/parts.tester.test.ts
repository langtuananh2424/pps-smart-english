import { describe, expect, test } from 'vitest'
import type { Bank } from '../practice/types'
import { buildParts } from './parts'

// Tester D-182: chia Phần/section từ groups có partId.
const q = (id: number, groupId: number | null) => ({ id, type: 'TRUE_FALSE', variant: 'TFNG', groupId }) as unknown as Bank['questions'][number]
const g = (id: number, sortOrder: number, partId: number | null = null) => ({ id, sortOrder, partId, title: 'G' + id }) as unknown as NonNullable<Bank['groups']>[number]
const bank = (groups: ReturnType<typeof g>[], questions: ReturnType<typeof q>[]) => ({ groups, questions }) as unknown as Bank

describe('buildParts với Phần', () => {
  test('nhóm con có sortOrder nhỏ hơn Phần vẫn nằm trong Phần; số câu liên tục; câu trực tiếp của Phần đứng trước', () => {
    const { parts, ordered } = buildParts(bank([g(2, 0, 1), g(1, 5), g(3, 9)], [q(10, 2), q(11, 1), q(12, 3), q(13, 2)]))
    expect(parts.map((p) => p.key)).toEqual(['g1', 'g3'])
    expect(parts[0].sections.map((s) => [s.group?.id, s.first, s.questions.map((x) => x.id)])).toEqual([[1, 0, [11]], [2, 1, [10, 13]]])
    expect(parts[1].first).toBe(3)
    expect(ordered.map((x) => x.id)).toEqual([11, 10, 13, 12])
  })

  test('partId mồ côi coi như cấp trên; Phần không có câu nào mà con có câu vẫn hiện', () => {
    const { parts } = buildParts(bank([g(1, 1), g(2, 2, 1), g(4, 3, 99)], [q(20, 2), q(21, 4), q(22, null)]))
    expect(parts.map((p) => p.key)).toEqual(['g1', 'g4', 'rest'])
    expect(parts[0].group?.id).toBe(1)
    expect(parts[0].questions.map((x) => x.id)).toEqual([20])
  })

  test('dữ liệu lồng hai cấp (lỗi) không làm mất câu', () => {
    const { ordered } = buildParts(bank([g(1, 1), g(2, 2, 1), g(3, 3, 2)], [q(30, 1), q(31, 2), q(32, 3)]))
    expect(ordered.map((x) => x.id).sort()).toEqual([30, 31, 32])
  })
})
