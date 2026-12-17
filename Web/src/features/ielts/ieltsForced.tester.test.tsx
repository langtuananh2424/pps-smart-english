import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

// Tester, D-222: khung IELTS bài Đọc Luyện ép nộp từng phần: số phần thật, chữ "phần này", và chỉ một Cam.
const q = (id: number, groupId: number) => ({ id, type: 'CHOICE_ONE', prompt: `Câu ${id}?`, payload: {}, groupId, choices: [{ id: id * 10, label: 'A', content: `Chọn ${id}` }] })
const g = (id: number) => ({ id, title: `Passage ${id}`, instruction: null, passageHtml: `<p>Bài ${id}</p>`, sortOrder: id, hasAudio: false, audioDurationMs: null })
const part = (id: number, done: boolean, inAttempt = false) => ({ groupId: id, title: `Passage ${id}`, correct: done ? 1 : null, total: 1, passPct: null, passed: null, inAttempt, done, attemptNo: done ? 1 : 0 })

test('lượt của phần 2: nhãn phần đúng, hộp nộp theo phần, gợi ý Cam không chồng Cam theo câu', async () => {
  setAccessToken('t')
  const bodies: unknown[] = []
  mockApi({
    '/api/auth/refresh': () => json(200, auth),
    '/api/banks/7': () => json(200, { id: 7, title: 'Reading', lessonId: null, isTrial: false, mode: 'PRACTICE', timeLimitSec: null, skill: 'READING', ielts: true, playbackMode: 'LOCKED', groups: [g(1), g(2), g(3)], questions: bodies.length ? [q(2, 2)] : [q(1, 1), q(2, 2), q(3, 3)] }),
    '/api/me/attempts?bankId=7&open=true&limit=1': () => json(200, { data: [] }),
    '/api/banks/7/forced-parts': () => json(200, { byPart: true, allDone: false, passed: null, parts: [part(1, true), part(2, false), part(3, false)] }),
    '/api/banks/7/attempts': (b) => { bodies.push(b); return json(201, { id: 9, bankId: 7, startedAt: 'x', timeLimitSec: null }) },
    '/api/attempts/9/progress': () => json(200, { attemptId: 9, paused: false, mode: 'PRACTICE' }),
    '/api/attempts/9/hints': () => json(403, { error: { code: 'hints_unavailable', message: 'x' } }),
    '/api/attempts/9/forced-hints': () => json(200, { hints: ['Chú ý từ phủ định'] }),
    '/api/attempts/9/submit': () => json(200, { id: 9, bankId: 7 }),
    '/api/attempts/9': () => json(200, { id: 9, bankId: 7, submittedAt: 'x', forced: { correctCount: 1, totalCount: 1, percent: 100, passed: null, passPct: 70, byPart: true, partRetry: true, allDone: false, attemptNo: 2, hintEveryN: 3, parts: [part(1, true), part(2, true, true), part(3, false)] } }),
  })
  renderAt('/ielts/7')
  await userEvent.click(await screen.findByRole('button', { name: 'Làm tiếp' }))
  expect(await screen.findByText('Phần 2/3 · Passage 2')).toBeInTheDocument()
  expect(bodies).toEqual([{ partIds: [2] }])
  expect(within(screen.getByRole('navigation', { name: 'Điều hướng câu' })).getByText(/2$/)).toBeInTheDocument()
  expect(await screen.findByText('Chú ý từ phủ định')).toBeInTheDocument()
  expect(screen.getAllByRole('button', { name: 'Hỏi Cam' })).toHaveLength(1)
  await userEvent.click(screen.getByRole('button', { name: 'Nộp phần này' }))
  await userEvent.click(await screen.findByRole('button', { name: 'Xác nhận nộp' }))
  const dlg = await screen.findByRole('alertdialog')
  expect(dlg).toHaveTextContent('Nộp phần này?')
  await userEvent.click(within(dlg).getByRole('button', { name: 'Xác nhận' }))
  expect(await screen.findByText('2/3 phần')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Phần tiếp theo' }))
  await waitFor(() => expect(bodies).toEqual([{ partIds: [2] }, { partIds: [3] }]))
})
