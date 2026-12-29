import { act, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'
import { asg, detail, row } from './fixtures'

// #282: hộp hỏi khi rời màn chấm còn chữ chưa lưu.
const err = (status: number, code: string) => json(status, { error: { code, message: 'x' } })
const A = '/api/classes/3/assignments'
const LIST = '/giang-day/lop/3/bai-giao/5'
const at = (attempt: number) => `${LIST}/bai-nop/${attempt}`
const sub = (text: string) => json(200, { assignmentId: 5, userId: 21, questionType: 'WRITING', submittedAt: '', writing: { sessionId: 1, status: 'SUBMITTED', question: { id: 77, prompt: 'Viết thư' }, turns: [], finalText: text, grade: null, createdAt: '' } })
const writing = (o = {}) => asg({ id: 5, bankId: null, bankTitle: null, questionId: 77, questionType: 'WRITING', mode: null, ...o })
const base = {
  '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: ['class.teach'], roles: ['TEACHER'] }),
  '/api/classes/3': () => json(200, detail),
  [A]: () => json(200, [writing()]),
  [`${A}/5/progress`]: () => json(200, [row(), row({ userId: 22, displayName: 'Nga', attemptId: 92 })]),
  [`${A}/5/attempts/91/grades`]: () => json(200, []),
  [`${A}/5/attempts/92/grades`]: () => json(200, []),
  [`${A}/5/submissions/91`]: () => sub('Bài của Minh'),
  [`${A}/5/submissions/92`]: () => sub('Bài của Nga'),
}
const ask = () => screen.findByRole('alertdialog', { name: 'Rời trang khi chưa lưu?' })

beforeEach(() => setAccessToken('t'))
afterEach(() => vi.unstubAllGlobals())

test('chưa gõ, hoặc gõ rồi xóa hết: rời trang không hỏi', async () => {
  mockApi(base)
  const router = renderAt(at(91))
  const box = await screen.findByLabelText('Nhận xét')
  await userEvent.type(box, 'a')
  await userEvent.clear(box)
  await act(() => router.navigate(LIST))
  expect(router.state.location.pathname).toBe(LIST)
})

test('chỉ gõ điểm cũng hỏi; lưu lỗi thì vẫn hỏi và giữ chữ; Thoát thì rời', async () => {
  mockApi({ ...base, [`${A}/5/attempts/91/grade`]: () => err(500, 'x') })
  const router = renderAt(at(91))
  await userEvent.type(await screen.findByLabelText('Điểm mới'), '80')
  await userEvent.click(screen.getByRole('button', { name: 'Lưu nhận xét' }))
  expect(await screen.findByRole('alert')).toBeInTheDocument()
  expect(screen.getByLabelText('Điểm mới')).toHaveValue('80')
  await userEvent.click(screen.getByRole('link', { name: 'Về tiến độ nộp bài' }))
  await userEvent.click(within(await ask()).getByRole('button', { name: 'Thoát' }))
  await waitFor(() => expect(router.state.location.pathname).toBe(LIST))
})

test('bài đã hủy từ đầu, hoặc bị hủy lúc lưu: chỉ đọc, rời không hỏi', async () => {
  mockApi({ ...base, [`${A}/5/attempts/91/grade`]: () => err(409, 'assignment_cancelled') })
  const router = renderAt(at(91))
  await userEvent.type(await screen.findByLabelText('Nhận xét'), 'Khá')
  await userEvent.click(screen.getByRole('button', { name: 'Lưu nhận xét' }))
  expect(await screen.findByText(/chỉ xem, không chấm thêm được/)).toBeInTheDocument()
  await act(() => router.navigate(LIST))
  expect(router.state.location.pathname).toBe(LIST)
})

test('chuyển thẳng sang bài học viên khác: hỏi, Thoát thì form của học viên mới phải trống', async () => {
  mockApi(base)
  const router = renderAt(at(91))
  await userEvent.type(await screen.findByLabelText('Nhận xét'), 'Nhận xét cho Minh')
  void router.navigate(at(92))
  await userEvent.click(within(await ask()).getByRole('button', { name: 'Thoát' }))
  expect(await screen.findByText('Bài của Nga')).toBeInTheDocument()
  expect(screen.getByLabelText('Nhận xét')).toHaveValue('')
})
