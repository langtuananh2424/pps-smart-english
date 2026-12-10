import { screen, within } from '@testing-library/react'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'
import type { Bank, Progress } from './types'

// D-190 + FR-EX-05: chế độ luyện tập có Kiểm tra từng câu (D-163); học viên bỏ trống câu cuối vẫn phải nộp được bài
// (hộp xác nhận liệt kê câu chưa làm). Hiện thanh dưới chỉ còn nút Kiểm tra bị khóa, không có đường nộp.
const mcq = (id: number) => ({ id, type: 'CHOICE_ONE', prompt: 'Chọn ' + id, payload: {}, choices: [{ id: id * 10, label: 'A', content: 'x' }, { id: id * 10 + 1, label: 'B', content: 'y' }] })
const bank: Bank = { id: 7, title: 'Bộ 1', lessonId: 1, isTrial: false, mode: 'PRACTICE', timeLimitSec: null, questions: [mcq(1), mcq(2)] } as Bank
const progress: Progress = { attemptId: 9, paused: false, retry: { maxRetries: 2, hintAfterWrong: 2, checks: [] } }

test('câu cuối bỏ trống ở chế độ có Kiểm tra: thanh dưới vẫn có nút Nộp bài bấm được', async () => {
  setAccessToken('t')
  mockApi({
    '/api/auth/refresh': () => json(200, auth),
    '/api/banks/7': () => json(200, bank),
    '/api/me/attempts?bankId=7&open=true&limit=1': () => json(200, { data: [{ id: 9, bankId: 7, startedAt: 'x' }] }),
    '/api/attempts/9/progress': () => json(200, progress),
  })
  renderAt('/bai-tap/7')
  const nav = within(await screen.findByRole('navigation', { name: 'Điều hướng câu hỏi' }))
  nav.getByRole('button', { name: /^Câu 2\b/ }).click()
  await screen.findByRole('article', { name: 'Câu 2' })
  expect(nav.queryByRole('button', { name: 'Kiểm tra' })).not.toBeInTheDocument()
  expect(nav.getByRole('button', { name: 'Nộp bài' })).toBeEnabled()
})
