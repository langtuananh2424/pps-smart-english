import { screen, waitFor } from '@testing-library/react'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

const PREVIEW = '/api/placement/preview'
const err = (status: number, code: string) => () => json(status, { error: { code, message: code } })
const ready = () => json(200, { questionCount: 24, timeLimitSec: 2100, questionsBySkill: { READING: 12, GRAMMAR: 12 } })
const guest = { '/api/catalog/courses': () => json(200, []) }
const member = {
  ...guest,
  '/api/auth/refresh': () => json(200, auth),
  '/api/me': () => json(200, { displayName: 'Lan' }),
  '/api/me/courses': () => json(200, []),
  '/api/me/qa': () => json(204),
}

beforeEach(() => {
  setAccessToken(null)
  localStorage.clear()
})
afterEach(() => vi.unstubAllGlobals())

test('khách thấy thẻ kèm số câu, thời gian và link vào bài', async () => {
  mockApi({ ...guest, [PREVIEW]: ready })
  renderAt('/khoa-hoc')
  const card = await screen.findByRole('link', { name: /Kiểm tra đầu vào miễn phí.*24 câu · 35 phút.*Làm bài/ })
  expect(card).toHaveAttribute('href', '/kiem-tra-dau-vao')
})

test('học viên đã có kết quả: hiện band và Xem kết quả, không hỏi thông tin đề', async () => {
  const calls = mockApi({ ...member, '/api/me/placement': () => json(200, { result: { attemptId: 7, submittedAt: 'x', overallBand: 4.5, skills: {}, recommendedCourse: null } }), [PREVIEW]: ready })
  renderAt('/khoa-hoc')
  expect(await screen.findByRole('link', { name: /Band hiện tại của bạn: 4\.5.*Xem kết quả/ })).toHaveAttribute('href', '/kiem-tra-dau-vao')
  expect(calls).not.toContain(PREVIEW)
})

test('học viên chưa làm thấy lời mời', async () => {
  mockApi({ ...member, '/api/me/placement': () => json(200, { result: null }), [PREVIEW]: ready })
  renderAt('/khoa-hoc')
  expect(await screen.findByRole('link', { name: /Kiểm tra đầu vào miễn phí/ })).toBeInTheDocument()
})

test('chưa có đề xuất bản thì ẩn thẻ', async () => {
  const calls = mockApi({ ...guest, [PREVIEW]: err(404, 'placement_unavailable') })
  renderAt('/khoa-hoc')
  await screen.findByText('Chưa có khóa nào khớp')
  await waitFor(() => expect(calls).toContain(PREVIEW))
  expect(screen.queryByRole('link', { name: /Kiểm tra đầu vào/ })).not.toBeInTheDocument()
})

test('hết lượt xem thông tin theo IP vẫn hiện thẻ, không có số câu', async () => {
  mockApi({ ...guest, [PREVIEW]: err(429, 'rate_limited') })
  renderAt('/khoa-hoc')
  const card = await screen.findByRole('link', { name: /Kiểm tra đầu vào miễn phí/ })
  expect(card).not.toHaveTextContent('câu')
})
