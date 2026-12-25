import { buildSkillParts } from './sections'
import type { PlacementGroup, PlacementQuestion, Started } from './types'

const q = (id: number, skill: string, groupId?: number) => ({ id, skill, groupId, type: 'CHOICE_ONE' }) as PlacementQuestion
const g = (id: number, sortOrder: number, partId?: number) => ({ id, sortOrder, partId }) as PlacementGroup
const build = (questions: PlacementQuestion[], groups?: PlacementGroup[]) => buildSkillParts({ questions, groups } as Started)
const brief = (ps: ReturnType<typeof build>) => ps.map((p) => [p.skill, p.no, p.first, p.questions.map((x) => x.id)])

test('có nhóm: theo kỹ năng xuất hiện trước, trong kỹ năng theo thứ tự nhóm, số câu chạy liên tục', () => {
  const questions = [q(1, 'LISTENING', 20), q(2, 'READING', 30), q(3, 'LISTENING', 10)]
  expect(brief(build(questions, [g(20, 2), g(30, 3), g(10, 1)]))).toEqual([
    ['LISTENING', 1, 0, [3]],
    ['LISTENING', 2, 1, [1]],
    ['READING', 1, 2, [2]],
  ])
})

test('không nhóm và groups vắng (lượt lưu cũ): một Part mỗi kỹ năng', () => {
  const questions = [q(1, 'READING', 9), q(2, 'GRAMMAR'), q(3, 'READING')]
  expect(brief(build(questions))).toEqual([['READING', 1, 0, [1, 3]], ['GRAMMAR', 1, 2, [2]]])
})

test('nhóm con nằm trong Part của nhóm cha, giữ section riêng', () => {
  const [part] = build([q(1, 'READING', 10), q(2, 'READING', 11)], [g(10, 1), g(11, 1, 10)])
  expect(part.sections.map((s) => [s.group?.id, s.first])).toEqual([[10, 0], [11, 1]])
  expect(part.group?.id).toBe(10)
})

test('Part lẫn kỹ năng thì tách, mỗi câu đúng một lần', () => {
  const questions = [q(1, 'LISTENING', 10), q(2, 'READING', 10), q(3, 'LISTENING'), q(4, 'GRAMMAR', 10)]
  const parts = build(questions, [g(10, 1)])
  expect(brief(parts)).toEqual([
    ['LISTENING', 1, 0, [1]],
    ['LISTENING', 2, 1, [3]],
    ['READING', 1, 2, [2]],
    ['GRAMMAR', 1, 3, [4]],
  ])
  expect(new Set(parts.map((p) => p.key)).size).toBe(parts.length)
})
