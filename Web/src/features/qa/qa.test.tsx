import { fireEvent, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

const answers = { selfLevel: 'MAT_GOC', goals: ['IELTS_CERT', 'STUDY_ABROAD'], targetBand: 6.5, weeklyHours: 'H3_5', skills: ['SPEAKING'] }
const base = {
  '/api/catalog/courses': () => json(200, []),
  '/api/catalog/course-suggestions': () => json(200, { basis: 'NONE', currentBand: null, targetBand: 6.5, primary: null, path: [] }),
  '/api/me': () => json(200, { displayName: 'Lan' }),
}

beforeEach(() => {
  setAccessToken(null)
  localStorage.clear()
})
afterEach(() => vi.unstubAllGlobals())

const btn = (name: RegExp | string) => screen.getByRole('button', { name })

async function fillAll(user: ReturnType<typeof userEvent.setup>) {
  await screen.findByText(/Câu 1 \/ 4/) // khách: chờ refresh phiên xong
  expect(btn('Tiếp tục')).toBeDisabled() // chưa chọn gì
  await user.click(btn(/^Mất gốc/))
  await user.click(btn('Tiếp tục'))
  await user.click(btn(/^Thi chứng chỉ IELTS/))
  await user.click(btn(/^Du học/))
  await user.click(btn(/^Công việc/)) // mục thứ 3 bị chặn
  expect(screen.getByRole('status')).toHaveTextContent('tối đa 2 mục')
  expect(btn(/^Công việc/)).toHaveAttribute('aria-pressed', 'false')
  await user.click(btn('Tiếp tục'))
  await user.click(btn('6.5'))
  await user.click(btn('Tiếp tục'))
  expect(btn('Xem gợi ý')).toBeDisabled() // chưa chọn thời gian
  await user.click(btn(/^3–5 giờ/))
  await user.click(btn(/^Nói/))
  await user.click(btn('Xem gợi ý'))
}

test('đăng nhập: đi đủ 4 bước rồi PUT đúng body và về /khoa-hoc', async () => {
  let put: unknown
  mockApi({ ...base, '/api/auth/refresh': () => json(200, auth), '/api/me/qa': (b) => (b ? ((put = b), json(204)) : json(204)), '/api/me/courses': () => json(200, []) })
  const router = renderAt('/goi-y-khoa')
  expect(await screen.findByText(/Câu 1 \/ 4/)).toBeInTheDocument()
  await fillAll(userEvent.setup())
  await waitFor(() => expect(router.state.location.pathname).toBe('/khoa-hoc'))
  expect(put).toEqual(answers)
})

test('khách: lưu localStorage thay vì gọi PUT', async () => {
  const calls = mockApi(base)
  const router = renderAt('/goi-y-khoa')
  await fillAll(userEvent.setup())
  await waitFor(() => expect(router.state.location.pathname).toBe('/khoa-hoc'))
  expect(JSON.parse(localStorage.getItem('pps.qa')!)).toEqual(answers)
  expect(calls).not.toContain('/api/me/qa')
})

test('làm lại: điền sẵn câu trả lời từ server', async () => {
  mockApi({ ...base, '/api/auth/refresh': () => json(200, auth), '/api/me/qa': () => json(200, { ...answers, selfLevel: 'CO_BAN', updatedAt: 'x' }) })
  renderAt('/goi-y-khoa')
  expect(await screen.findByRole('button', { name: /^Cơ bản/ })).toHaveAttribute('aria-pressed', 'true')
  expect(btn('Tiếp tục')).toBeEnabled()
})

test('khách làm lại: điền sẵn từ localStorage', async () => {
  localStorage.setItem('pps.qa', JSON.stringify(answers))
  mockApi(base)
  renderAt('/goi-y-khoa')
  expect(await screen.findByRole('button', { name: /^Mất gốc/ })).toHaveAttribute('aria-pressed', 'true')
})

async function register(user: ReturnType<typeof userEvent.setup>) {
  await user.type(await screen.findByLabelText('Tên hiển thị'), 'Lan')
  await user.type(screen.getByLabelText('Tên đăng nhập'), 'lan.anh')
  await user.type(screen.getByLabelText('Email (không bắt buộc)'), 'lan@example.com')
  await user.type(screen.getByLabelText('Mật khẩu'), 'matkhau123')
  await user.type(screen.getByLabelText('Nhập lại mật khẩu'), 'matkhau123')
  fireEvent.change(screen.getByLabelText('Ngày sinh'), { target: { value: '2000-01-01' } })
  await user.click(await screen.findByRole('checkbox'))
  await user.click(screen.getByRole('button', { name: 'Đăng ký' }))
}

test('sau đăng ký: server chưa có Q&A (204) thì PUT rồi xóa localStorage', async () => {
  localStorage.setItem('pps.qa', JSON.stringify(answers))
  let put: unknown
  mockApi({ '/api/auth/register': () => json(201, auth), '/api/me/qa': (b) => (b ? ((put = b), json(204)) : json(204)) })
  renderAt('/dang-ky')
  await register(userEvent.setup())
  await waitFor(() => expect(put).toEqual(answers))
  expect(localStorage.getItem('pps.qa')).toBeNull()
})

test('sau đăng ký: server đã có Q&A thì chỉ xóa localStorage, không ghi đè', async () => {
  localStorage.setItem('pps.qa', JSON.stringify(answers))
  let put = false
  mockApi({ '/api/auth/register': () => json(201, auth), '/api/me/qa': (b) => ((put ||= !!b), json(200, { ...answers, updatedAt: 'x' })) })
  renderAt('/dang-ky')
  await register(userEvent.setup())
  await waitFor(() => expect(localStorage.getItem('pps.qa')).toBeNull())
  expect(put).toBe(false)
})

test('lỗi khi đồng bộ không chặn đăng nhập và giữ localStorage', async () => {
  localStorage.setItem('pps.qa', JSON.stringify(answers))
  mockApi({ '/api/auth/register': () => json(201, auth), '/api/me/qa': () => json(500, { error: { code: 'X', message: 'lỗi' } }) })
  const router = renderAt('/dang-ky')
  await register(userEvent.setup())
  await waitFor(() => expect(router.state.location.pathname).toBe('/'))
  expect(localStorage.getItem('pps.qa')).not.toBeNull()
})

test('chữ Q&A lấy từ CMS: đổi câu hỏi, nhãn, thứ tự và ẩn lựa chọn (#130)', async () => {
  const o = (code: string, label: string, enabled = true) => ({ code, label, description: null, enabled })
  mockApi({
    ...base,
    '/api/qa/content': () =>
      json(200, {
        steps: [
          { topic: 'Trình độ', title: 'Bạn đang ở trình độ nào?', description: null },
          { topic: 'Mục tiêu', title: 'Mục tiêu học của bạn?', description: 'Chọn tối đa 2 mục.' },
          { topic: 'Band', title: 'Band mong muốn?', description: null },
          { topic: 'Thời gian', title: 'Mỗi tuần học bao lâu?', description: null },
        ],
        selfLevels: [o('KHA', 'Khá tốt'), o('TRUNG_CAP', 'Trung cấp'), o('CO_BAN', 'Cơ bản'), o('MAT_GOC', 'Mới bắt đầu')],
        goals: [o('IELTS_CERT', 'IELTS'), o('STUDY_ABROAD', 'Du học'), o('WORK', 'Đi làm'), o('SCHOOL', 'Ở trường'), o('UNSURE', 'Chưa rõ', false)],
        weeklyHours: [o('LT3', 'Dưới 3 giờ'), o('H3_5', '3–5 giờ'), o('H5_10', '5–10 giờ'), o('GT10', 'Trên 10 giờ')],
        skills: [o('LISTENING', 'Nghe'), o('SPEAKING', 'Nói'), o('READING', 'Đọc'), o('WRITING', 'Viết')],
      }),
  })
  renderAt('/goi-y-khoa')
  const user = userEvent.setup()
  expect(await screen.findByRole('heading', { name: 'Bạn đang ở trình độ nào?' })).toBeInTheDocument()
  const levels = screen.getAllByRole('button', { pressed: false }).map((b) => b.textContent ?? '')
  expect(levels.findIndex((t) => t.startsWith('Khá tốt'))).toBeLessThan(levels.findIndex((t) => t.startsWith('Mới bắt đầu')))
  await user.click(btn(/^Mới bắt đầu/))
  await user.click(btn('Tiếp tục'))
  expect(screen.getByRole('heading', { name: 'Mục tiêu học của bạn?' })).toBeInTheDocument()
  expect(screen.getByRole('button', { name: /^IELTS/ })).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: /^Chưa rõ/ })).not.toBeInTheDocument() // CMS đã ẩn
})

test('đã chọn một lựa chọn rồi CMS ẩn nó: vẫn hiện để giữ câu trả lời', async () => {
  localStorage.setItem('pps.qa', JSON.stringify({ ...answers, goals: ['UNSURE'] }))
  const o = (code: string, label: string, enabled = true) => ({ code, label, description: null, enabled })
  mockApi({
    ...base,
    '/api/qa/content': () =>
      json(200, {
        steps: [0, 1, 2, 3].map((i) => ({ topic: `Chủ đề ${i}`, title: `Câu hỏi ${i}`, description: null })),
        selfLevels: [o('MAT_GOC', 'Mất gốc'), o('CO_BAN', 'Cơ bản'), o('TRUNG_CAP', 'Trung cấp'), o('KHA', 'Khá')],
        goals: [o('IELTS_CERT', 'IELTS'), o('STUDY_ABROAD', 'Du học'), o('WORK', 'Đi làm'), o('SCHOOL', 'Ở trường'), o('UNSURE', 'Chưa rõ', false)],
        weeklyHours: [o('LT3', 'Dưới 3 giờ'), o('H3_5', '3–5 giờ'), o('H5_10', '5–10 giờ'), o('GT10', 'Trên 10 giờ')],
        skills: [o('LISTENING', 'Nghe'), o('SPEAKING', 'Nói'), o('READING', 'Đọc'), o('WRITING', 'Viết')],
      }),
  })
  renderAt('/goi-y-khoa')
  const user = userEvent.setup()
  await user.click(await screen.findByRole('button', { name: 'Tiếp tục' }))
  expect(screen.getByRole('button', { name: /^Chưa rõ/ })).toHaveAttribute('aria-pressed', 'true')
})
