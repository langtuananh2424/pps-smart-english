import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'
import { ATT, attempt, err, guest, live, PATH, result } from './liveFixtures'

// Tester, D-269: lượt thiếu kỹ năng ghép với màn làm bằng link, hết lượt làm lại và trang chọn đề.
const TESTS = '/api/placement/tests'
const member = { '/api/auth/refresh': () => json(200, auth), '/api/placement/my-live': () => json(200, { attemptId: null }) }
const exam = (id: number) => ({ id, kind: 'IELTS', title: `Đề ${id}`, questionCount: 2, timeLimitSec: 1800, questionsBySkill: { READING: 2 } })
const full = result({ attemptId: 1, testId: 1, testTitle: 'Đề 1', overallBand: 4.5, pendingSkills: [] })
const partial = (testId: number) => result({ attemptId: 8, testId, testTitle: `Đề ${testId}`, partial: true, pendingSkills: [] })
const mine = (...results: unknown[]) => ({ '/api/me/placement': () => json(200, { result: results[0], results }) })

beforeEach(() => {
  setAccessToken(null)
  localStorage.clear()
  sessionStorage.clear()
})
afterEach(() => { vi.restoreAllMocks(); vi.unstubAllGlobals() })

test('khách chờ chấm ca chỉ có Viết: không hứa band tổng, không gợi ý khóa, không chữ null', async () => {
  guest()
  mockApi({ [ATT]: () => json(200, attempt(live('GRADING', null, ['WRITING'], {}, ['WRITING']), result({ partial: true, skills: {}, pendingSkills: ['WRITING'] }))) })
  renderAt(PATH)
  expect(await screen.findByText('Kết quả tính riêng từng kỹ năng.')).toBeInTheDocument()
  expect(screen.getByText('Giáo viên đang chấm bài')).toBeInTheDocument()
  expect(document.body.textContent).not.toMatch(/null|undefined|NaN|band tổng|KHÓA GỢI Ý|Nghe|0\/0/i)
})

test('khách xong ca CEFR chỉ có Nói: hiện trình độ và %, không điểm chung', async () => {
  guest()
  mockApi({ [ATT]: () => json(200, attempt(live('DONE', null, ['SPEAKING'], {}, ['SPEAKING']), result({ kind: 'CEFR', partial: true, skills: {}, pendingSkills: [], manualSkills: { SPEAKING: { band: null, percent: 0, level: 'PRE_A1', comment: null } } }))) })
  renderAt(PATH)
  expect(await screen.findByText('Kết quả tính riêng từng kỹ năng.')).toBeInTheDocument()
  expect(screen.getByText('Dưới A1')).toBeInTheDocument()
  expect(document.body.textContent).not.toMatch(/null|undefined|NaN|Trình độ CEFR|sẽ được bổ sung|KHÓA GỢI Ý/)
})

test('hết lượt làm lại: vẫn thấy band tổng đã có khi lượt mới nhất thiếu kỹ năng', async () => {
  const u = userEvent.setup()
  mockApi({
    ...member, ...mine(partial(1), full), [TESTS]: () => json(200, [exam(1)]),
    '/api/placement/attempts': () => json(409, { error: { code: 'placement_retakes_exhausted', message: 'hết lượt', details: { used: 1, allowed: 1, testId: 1 } } }),
  })
  renderAt(PATH)
  await u.type(await screen.findByLabelText('Số điện thoại'), '0912345678')
  expect(screen.getByLabelText('Band tổng')).toBeInTheDocument()
  await u.click(screen.getByRole('button', { name: 'Làm lại' }))
  await waitFor(() => expect(screen.queryByLabelText('Số điện thoại')).not.toBeInTheDocument())
  expect(await screen.findByLabelText('Band tổng')).toBeInTheDocument()
})

test('thẻ ở trang Khóa học nêu band của đề khác thì "Xem kết quả" phải cho thấy band đó', async () => {
  const u = userEvent.setup()
  mockApi({ ...member, ...mine(partial(2), full), [TESTS]: () => json(200, [exam(1), exam(2)]) })
  renderAt('/khoa-hoc')
  await u.click(await screen.findByRole('link', { name: /Band hiện tại của bạn: 4\.5/ }))
  await screen.findByText('Kết quả tính riêng từng kỹ năng.')
  expect(screen.getByLabelText('Band tổng')).toBeInTheDocument()
})

test('link mà kỹ năng của ca không còn câu: báo link hỏng, không hiện form', async () => {
  mockApi({ [TESTS]: () => json(200, []), '/api/placement/links/resolve': () => err(404, 'placement_link_invalid') })
  renderAt(`${PATH}?link=L`)
  expect(await screen.findByRole('heading', { name: 'Link không còn hiệu lực' })).toBeInTheDocument()
  expect(screen.queryByLabelText('Số điện thoại')).not.toBeInTheDocument()
})
