import { cleanup, screen, waitFor } from '@testing-library/react'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

const TESTS = '/api/placement/tests'
const err = (status: number, code: string) => () => json(status, { error: { code, message: code } })
const ready = () => json(200, [
  { id: 1, title: 'IELTS 1', kind: 'IELTS', questionCount: 24, timeLimitSec: 2100, questionsBySkill: { READING: 12, GRAMMAR: 12 } },
  { id: 2, title: 'CEFR 1', kind: 'CEFR', questionCount: 24, timeLimitSec: 2100, questionsBySkill: { READING: 12, GRAMMAR: 12 } },
])
const result = { attemptId: 7, testId: 1, testTitle: 'IELTS 1', kind: 'IELTS', submittedAt: 'x', overallBand: 4.5, overallLevel: null, skills: {}, recommendedCourse: null }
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

test('khách thấy thẻ kèm số đề và link vào chọn đề', async () => {
  mockApi({ ...guest, [TESTS]: ready })
  renderAt('/khoa-hoc')
  const card = await screen.findByRole('link', { name: /Kiểm tra đầu vào miễn phí.*2 đề.*Làm bài/ })
  expect(card).toHaveAttribute('href', '/kiem-tra-dau-vao')
})

test('học viên đã có kết quả: hiện band, không cần tải danh sách đề', async () => {
  const calls = mockApi({ ...member, '/api/me/placement': () => json(200, { result, results: [result] }), [TESTS]: ready })
  renderAt('/khoa-hoc')
  expect(await screen.findByRole('link', { name: /Band hiện tại của bạn: 4\.5.*Xem kết quả/ })).toHaveAttribute('href', '/kiem-tra-dau-vao')
  expect(calls).not.toContain(TESTS)
})

test('lượt mới nhất là CEFR: hiện tên đề', async () => {
  const cefr = { ...result, testId: 2, testTitle: 'CEFR 1', kind: 'CEFR', overallBand: null }
  mockApi({ ...member, '/api/me/placement': () => json(200, { result: cefr, results: [cefr, result] }), [TESTS]: ready })
  renderAt('/khoa-hoc')
  const card = await screen.findByRole('link', { name: /Bài gần nhất: CEFR 1/ })
  expect(card).not.toHaveTextContent('Band hiện tại')
})

test('lượt CEFR đã quy đổi: hiện trình độ hiện tại', async () => {
  const cefr = { ...result, testId: 2, testTitle: 'CEFR 1', kind: 'CEFR', overallBand: null, overallLevel: 'PRE_A1' }
  mockApi({ ...member, '/api/me/placement': () => json(200, { result: cefr, results: [cefr, result] }) })
  renderAt('/khoa-hoc')
  expect(await screen.findByRole('link', { name: /Trình độ hiện tại của bạn: Dưới A1.*Xem kết quả/ })).toBeInTheDocument()
})

test('D-269: lượt thiếu kỹ năng không che band tổng đã có, ở thẻ và ở trang kiểm tra', async () => {
  const partial = { ...result, attemptId: 8, overallBand: null, partial: true }
  const mine = { '/api/me/placement': () => json(200, { result: partial, results: [partial, result] }), '/api/placement/my-live': () => json(200, { attemptId: null }), [TESTS]: ready }
  mockApi({ ...member, ...mine })
  renderAt('/khoa-hoc')
  expect(await screen.findByRole('link', { name: /Band hiện tại của bạn: 4\.5/ })).toBeInTheDocument()
  cleanup()
  renderAt('/kiem-tra-dau-vao')
  expect(await screen.findByText('Kết quả tính riêng từng kỹ năng.')).toBeInTheDocument()
  expect(screen.getByLabelText('Band tổng')).toBeInTheDocument()
})

test('học viên chưa làm thấy lời mời', async () => {
  mockApi({ ...member, '/api/me/placement': () => json(200, { result: null, results: [] }), [TESTS]: ready })
  renderAt('/khoa-hoc')
  expect(await screen.findByRole('link', { name: /Kiểm tra đầu vào miễn phí/ })).toBeInTheDocument()
})

test('chưa có đề xuất bản và chưa có kết quả thì ẩn thẻ', async () => {
  const calls = mockApi({ ...member, '/api/me/placement': () => json(200, { result: null, results: [] }), [TESTS]: () => json(200, []) })
  renderAt('/khoa-hoc')
  await screen.findByText('Chưa có khóa nào khớp')
  await waitFor(() => expect(calls).toContain(TESTS))
  expect(screen.queryByRole('link', { name: /Kiểm tra đầu vào/ })).not.toBeInTheDocument()
})

test('hết lượt xem thông tin theo IP vẫn hiện thẻ, không có số câu', async () => {
  mockApi({ ...guest, [TESTS]: err(429, 'rate_limited') })
  renderAt('/khoa-hoc')
  const card = await screen.findByRole('link', { name: /Kiểm tra đầu vào miễn phí/ })
  expect(card).not.toHaveTextContent('câu')
})
