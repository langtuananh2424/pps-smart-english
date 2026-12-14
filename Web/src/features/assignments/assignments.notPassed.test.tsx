import { statusOf } from './view'
import type { Assignment } from './types'

const a = (myStatus: Assignment['myStatus']): Assignment => ({ id: 1, classId: 3, bankId: 41, bankTitle: 'Bộ video', questionId: null, questionType: null, dueAt: '2099-01-01T00:00:00Z', status: 'OPEN', wholeClass: true, myStatus })

test('bài đã nộp nhưng chưa có lượt đạt hiện "Đã nộp, chưa đạt" và không bị coi là việc cần làm', () => {
  expect(statusOf(a('NOT_PASSED'))).toEqual({ label: 'Đã nộp, chưa đạt', tone: 'danger' })
  expect(statusOf(a('SUBMITTED')).label).toBe('Đã nộp')
})
