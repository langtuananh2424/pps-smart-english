import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../../lib/api'
import { auth, json, mockApi, renderAt } from '../../../testUtils'

// #113: màn /bai-tap/:id (Làm lại, tải lại trang, mở link) gửi lượt không courseId; backend tự chọn khóa hoặc trả 400 practice_set_course_required.
const bank = {
  id: 7, title: 'Đề ngữ pháp', lessonId: null, isTrial: false, mode: 'PRACTICE', timeLimitSec: null,
  questions: [{ id: 1, type: 'CONNECTIVE_MCQ', prompt: 'Câu một?', payload: {}, choices: [{ id: 11, label: 'A', content: 'a' }, { id: 12, label: 'B', content: 'b' }] }],
  groups: [],
}

const base = {
  '/api/auth/refresh': () => json(200, auth),
  '/api/banks/7': () => json(200, bank),
  '/api/me/attempts?bankId=7&open=true&limit=1': () => json(200, { data: [] }),
}

beforeEach(() => setAccessToken('t'))
afterEach(() => vi.unstubAllGlobals())

test('Làm lại không có courseId: backend tự chọn khóa (201) thì vào làm bài', async () => {
  let sent: unknown
  mockApi({
    ...base,
    '/api/banks/7/attempts': (b) => {
      sent = b
      return json(201, { id: 9, bankId: 7, startedAt: 'x', timeLimitSec: null, mode: 'PRACTICE' })
    },
    '/api/attempts/9/progress': () => json(200, { attemptId: 9, paused: false, remainingSec: null, mode: 'PRACTICE' }),
    '/api/attempts/9/hints': () => json(200, []),
    '/api/attempts/9/draft': () => json(200, { attemptId: 9, paused: false, mode: 'PRACTICE' }),
  })
  renderAt('/bai-tap/7')
  await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
  expect(await screen.findByRole('article', { name: 'Câu 1' })).toBeInTheDocument()
  expect(sent).not.toHaveProperty('courseId')
})

test('backend không chọn được khóa (400 practice_set_course_required): hiện thông báo kèm link về /bai-tap', async () => {
  const msg = 'Hãy mở đề từ trang Luyện tập của khóa học để bắt đầu.'
  mockApi({
    ...base,
    '/api/banks/7/attempts': () => json(400, { error: { code: 'practice_set_course_required', message: msg } }),
  })
  renderAt('/bai-tap/7')
  await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
  const card = await screen.findByRole('alert')
  expect(card).toHaveTextContent(msg)
  expect(screen.getByRole('link', { name: 'Về danh sách bài tập' })).toHaveAttribute('href', '/bai-tap')
  expect(screen.queryByRole('article', { name: 'Câu 1' })).not.toBeInTheDocument()
})
