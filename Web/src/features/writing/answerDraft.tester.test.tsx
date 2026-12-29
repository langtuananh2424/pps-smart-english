import { act, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { apiError, auth, json, renderAt } from '../../testUtils'

// #281, #279: ô "Câu trả lời của bạn" không mất chữ khi hết lượt, và không còn chữ cũ khi đã gửi được.
const KEY = 'writing:answer:3'
const session = (over = {}) => ({
  sessionId: 3, status: 'ACTIVE', question: { id: 8, prompt: 'Online learning?', payload: {} }, createdAt: 'x',
  turns: [{ role: 'CAM', text: 'Online learning?' }, { role: 'CAM', text: 'Vì sao?' }], ...over,
})
function wire(answer: () => Response | Promise<Response>, view: () => unknown = () => session()) {
  const sent: unknown[] = []
  vi.stubGlobal('fetch', async (url: string, init?: RequestInit) => {
    if (url === '/api/auth/refresh') return json(200, auth)
    if (url === '/api/me/writing?questionId=8&limit=1') return json(200, { data: [{ sessionId: 3, questionId: 8, status: 'ACTIVE', createdAt: 'x' }] })
    if (url === '/api/writing/sessions/3') return json(200, view())
    if (url === '/api/writing/sessions/3/answer') { sent.push(JSON.parse(String(init?.body))); return answer() }
    return json(404)
  })
  return sent
}
const box = () => screen.findByLabelText('Câu trả lời của bạn')

beforeEach(() => { setAccessToken(null); sessionStorage.clear() })
afterEach(() => vi.unstubAllGlobals())

test('402: bấm Mua thêm lượt không bị hỏi, quay lại màn Viết thì chữ còn nguyên', async () => {
  wire(() => apiError(402, 'hết', { products: [] }))
  const router = renderAt('/viet/8')
  await userEvent.type(await box(), 'Vì linh hoạt')
  await userEvent.click(screen.getByRole('button', { name: 'Gửi trả lời' }))
  await userEvent.click(await screen.findByRole('link', { name: 'Mua thêm lượt' }))
  await waitFor(() => expect(router.state.location.pathname).toBe('/vi-luot/mua-them'))
  expect(sessionStorage.getItem(KEY)).toBe('Vì linh hoạt')
  await act(() => router.navigate(-1))
  expect(await box()).toHaveValue('Vì linh hoạt')
})

test('gửi được mà không có job (jobId null): ô trống, gửi câu kế không kèm chữ cũ', async () => {
  let turns = session().turns
  const sent = wire(() => {
    turns = [...turns, { role: 'STUDENT', text: 'Một' }, { role: 'CAM', text: 'Ví dụ?' }]
    return json(202, { jobId: null, sessionStatus: 'ACTIVE' })
  }, () => session({ turns }))
  const router = renderAt('/viet/8')
  await userEvent.type(await box(), 'Một')
  await userEvent.click(screen.getByRole('button', { name: 'Gửi trả lời' }))
  await waitFor(async () => expect(await box()).toHaveValue(''))
  expect(sessionStorage.getItem(KEY)).toBeNull()
  // ô trống thì rời màn không bị hỏi
  await userEvent.type(await box(), 'Hai')
  await userEvent.click(screen.getByRole('button', { name: 'Gửi trả lời' }))
  await waitFor(() => expect(sent).toHaveLength(2))
  expect(JSON.stringify(sent[1])).toContain('Hai')
  expect(JSON.stringify(sent[1])).not.toContain('Một')
  await waitFor(async () => expect(await box()).toHaveValue(''))
  await act(() => router.navigate('/bai-tap'))
  expect(router.state.location.pathname).toBe('/bai-tap')
})

test('lỗi 503 rồi gửi lại được: lần hai xóa ô và thông báo lỗi', async () => {
  let fail = true
  wire(() => (fail ? apiError(503, 'x') : json(202, { jobId: null, sessionStatus: 'ACTIVE' })))
  renderAt('/viet/8')
  await userEvent.type(await box(), 'abc')
  await userEvent.click(screen.getByRole('button', { name: 'Gửi trả lời' }))
  expect(await screen.findByRole('alert')).toHaveTextContent('đang bận')
  expect(await box()).toHaveValue('abc')
  expect(sessionStorage.getItem(KEY)).toBe('abc')
  fail = false
  await userEvent.click(screen.getByRole('button', { name: 'Gửi trả lời' }))
  await waitFor(async () => expect(await box()).toHaveValue(''))
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  expect(await box()).not.toHaveAttribute('readonly')
  expect(within(document.body).getByText('0 từ · Bản nháp')).toBeInTheDocument()
})
