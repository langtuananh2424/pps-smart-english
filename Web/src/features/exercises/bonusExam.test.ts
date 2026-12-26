import { walletOf } from '../home/api'
import type { Quota } from '../home/types'
import { examView } from './format'
import { actionsOf, statusLines } from './testsView'
import type { CourseTest, ExamStatus } from './types'

// FR-COM-08: khóa mở kèm không được thi, lượt lấy ở ví khóa chính.
test('bài thi khóa chỉ mở kèm: mời mua khóa để thi', () => {
  const t = { kind: 'FINAL', reason: 'PURCHASE_REQUIRED', unlocked: false, bankId: 3, lastResult: null, inProgressAttemptId: null } as unknown as CourseTest
  expect(statusLines(t, 50)).toContain('Cần mua khóa để thi')
  expect(actionsOf(t, 7, 'ielts')).toEqual([{ label: 'Mua khóa để thi', to: '/thanh-toan?khoa=ielts' }])
  const s = { bankId: 3, unlocked: false, reason: 'PURCHASE_REQUIRED', attemptsUsed: 0, attemptsAllowed: 1 } as ExamStatus
  expect(examView(s)).toEqual({ kind: 'buy', subtitle: 'Cần mua khóa để thi' })
})

test('walletOf: khóa mở kèm dùng ví khóa chính', () => {
  const quota = { pool: 0, bonusWallets: { 2: 1 }, courses: [{ courseId: 1, remaining: 9 }] } as unknown as Quota
  expect(walletOf(quota, 2)?.remaining).toBe(9)
  expect(walletOf(quota, 1)?.remaining).toBe(9)
  expect(walletOf(quota, 3)).toBeUndefined()
})
