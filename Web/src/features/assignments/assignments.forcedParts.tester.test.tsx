import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { apiError, auth, json, mockApi, renderAt } from '../../testUtils'
import type { Assignment } from './types'

// Tester, D-224: Luyện ép nộp từng phần trong bài giao (StartCard, AssignmentRunPage, AssignmentResult, AttemptResultPage) và hàng đợi.
const inH = (h: number) => new Date(Date.now() + h * 3600_000).toISOString()
const asg = (extra: Partial<Assignment> = {}): Assignment => ({ id: 1, classId: 3, bankId: 41, bankTitle: 'Bộ đọc', questionId: null, questionType: null, dueAt: inH(72), status: 'OPEN', wholeClass: true, myStatus: 'NOT_SUBMITTED', ...extra })
const IDS = [1, 2, 3]
const bankOf = (parts: number[]) => ({
  id: 41, title: 'Bộ đọc', lessonId: null, isTrial: false, mode: 'PRACTICE', timeLimitSec: null, playbackMode: 'LOCKED',
  groups: IDS.map((id) => ({ id, title: `Part ${id}`, instruction: null, passageHtml: null, sortOrder: id, hasAudio: false, audioDurationMs: null })),
  questions: parts.map((id) => ({ id, type: 'CHOICE_ONE', prompt: `Câu ${id}`, payload: {}, groupId: id, choices: [{ id: id * 10, label: 'A', content: `Chọn ${id}` }] })),
})
type Fail = () => Response | null

// Máy chủ giả có trạng thái: một lượt mở, start trả lượt đang dở (bài giao 200, tự học 409) như AttemptService.
function server({ done = [], open = null, failed = [], startFails = () => null, partsFail = () => null, myStatus = 'NOT_SUBMITTED', assigned = false }: {
  done?: number[]; open?: number | null; failed?: number[]; startFails?: Fail; partsFail?: Fail; myStatus?: Assignment['myStatus']; assigned?: boolean }) {
  const s = { done: new Set(done), open, attempts: {} as Record<number, number[]>, next: 5, bodies: [] as unknown[], selfBodies: [] as unknown[] }
  if (open) { s.attempts[5] = [open]; s.next = 6 }
  let openId: number | null = open ? 5 : null
  const parts = (cur: number[] = []) => IDS.map((id) => ({ groupId: id, title: `Part ${id}`, correct: s.done.has(id) ? 1 : null, total: 1, passPct: 70, passed: s.done.has(id) ? !failed.includes(id) : false, inAttempt: cur.includes(id), done: s.done.has(id), attemptNo: s.done.has(id) ? 1 : 0 }))
  const allDone = () => IDS.every((id) => s.done.has(id))
  const status = () => partsFail() ?? json(200, { byPart: true, allDone: allDone(), passed: null, parts: parts() })
  const result = (id: number) => ({ id, bankId: 41, submittedAt: inH(0), ...(assigned && { assignment: { classId: 3, id: 1 } }), forced: { correctCount: 1, totalCount: 1, percent: 100, passed: null, byPart: true, partRetry: true, allDone: allDone(), attemptNo: 1, hintEveryN: 3, parts: parts(s.attempts[id]), ...(allDone() && { overallCorrect: 3, overallTotal: 3 }) } })
  const begin = (b: unknown) => { openId = s.next++; s.attempts[openId] = (b as { partIds?: number[] }).partIds ?? IDS; return openId }
  const routes: Record<string, (b: unknown) => Response> = {
    '/api/auth/refresh': () => json(200, auth),
    '/api/me': () => json(200, { displayName: 'Lan' }),
    '/api/grammar-elements': () => json(200, []),
    '/api/me/assignments/1': () => json(200, asg({ myStatus })),
    '/api/classes/3/assignments/1/mine': () => json(200, { assignmentId: 1, status: 'SUBMITTED', attemptId: 99, submittedAt: inH(-1), aiScore: null, maxScore: null, finalScore: null, teacherComment: null, retriesLeft: null }),
    '/api/classes/3/assignments/1/forced-parts': status,
    '/api/banks/41/forced-parts': status,
    '/api/banks/41': () => json(200, bankOf(openId ? s.attempts[openId] : IDS)),
    '/api/me/attempts?bankId=41&open=true&limit=1': () => json(200, { data: openId ? [{ id: openId, bankId: 41 }] : [] }),
    '/api/classes/3/assignments/1/start': (b) => { s.bodies.push(b); return startFails() ?? json(200, { id: openId ?? begin(b), bankId: 41, startedAt: inH(0), timeLimitSec: null }) },
    '/api/banks/41/attempts': (b) => {
      s.selfBodies.push(b)
      if (openId) return json(409, { error: { code: 'attempt_in_progress', message: 'x', details: { attemptId: openId } } })
      return startFails() ?? json(201, { id: begin(b), bankId: 41, startedAt: inH(0), timeLimitSec: null })
    },
  }
  for (let id = 5; id < 12; id++) {
    routes[`/api/attempts/${id}`] = () => json(200, openId === id ? { id, bankId: 41, startedAt: inH(0) } : result(id))
    routes[`/api/attempts/${id}/progress`] = () => json(200, { attemptId: id, paused: false })
    routes[`/api/attempts/${id}/forced-hints`] = () => json(200, { hints: [] })
    routes[`/api/attempts/${id}/submit`] = () => { openId = null; s.attempts[id].forEach((p) => s.done.add(p)); return json(200, result(id)) }
  }
  s.attempts[99] = [3]
  routes['/api/attempts/99'] = () => json(200, result(99))
  mockApi(routes)
  return s
}
const submitPart = async (n: number) => {
  await userEvent.click(await screen.findByRole('radio', { name: new RegExp(`Chọn ${n}`) }))
  await userEvent.click(screen.getByRole('button', { name: 'Nộp phần này' }))
  await userEvent.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Nộp phần này' }))
  await screen.findByText(/\d\/3 phần/)
}
const next = () => userEvent.click(screen.getByRole('button', { name: 'Phần tiếp theo' }))

beforeEach(() => setAccessToken('t'))
afterEach(() => vi.unstubAllGlobals())

describe('bài giao nộp từng phần', () => {
  test('Bắt đầu → phần 1 → 2 → 3 → Xem tổng kết, mỗi lượt đúng một partId', async () => {
    const s = server({})
    const router = renderAt('/lop/3/bai-giao/1')
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu làm bài' }))
    expect(await screen.findByText('Phần 1/3 · Part 1')).toBeInTheDocument()
    await submitPart(1)
    await next()
    expect(await screen.findByText('Phần 2/3 · Part 2')).toBeInTheDocument()
    await submitPart(2)
    await next()
    await submitPart(3)
    expect(s.bodies).toEqual([{ partIds: [1] }, { partIds: [2] }, { partIds: [3] }])
    expect(router.state.location.pathname).toBe('/lop/3/bai-giao/1/lam-bai/7')
    await userEvent.click(screen.getByRole('button', { name: 'Xem tổng kết' }))
    expect(screen.getByLabelText('Kết quả')).toHaveTextContent('3/3')
  })

  test('mất mạng khi bấm Phần tiếp theo: báo trong popup, bấm lại vẫn đúng phần', async () => {
    let fail = false
    const s = server({ startFails: () => (fail ? apiError(503, 'Hệ thống bận') : null) })
    renderAt('/lop/3/bai-giao/1')
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu làm bài' }))
    await submitPart(1)
    fail = true
    await next()
    expect(await within(screen.getByRole('alertdialog')).findByRole('alert')).toHaveTextContent('Hệ thống bận')
    fail = false
    await next()
    expect(await screen.findByText('Phần 2/3 · Part 2')).toBeInTheDocument()
    expect(s.bodies).toEqual([{ partIds: [1] }, { partIds: [2] }, { partIds: [2] }])
  })

  test('đang dở phần 3 trong khi phần 2 chưa làm: nộp xong phần 3 thì Phần tiếp theo là phần 2, không lặp phần 3', async () => {
    const s = server({ done: [1], open: 3 })
    renderAt('/lop/3/bai-giao/1')
    await userEvent.click(await screen.findByRole('button', { name: 'Làm tiếp' }))
    expect(await screen.findByText('Phần 3/3 · Part 3')).toBeInTheDocument()
    await submitPart(3)
    await next()
    await waitFor(() => expect(s.bodies).toHaveLength(2))
    expect(s.bodies[1]).toEqual({ partIds: [2] })
  })

  test('forced-parts lỗi: không được lặng lẽ mở một lượt làm cả bài', async () => {
    const s = server({ partsFail: () => apiError(500, 'lỗi') })
    renderAt('/lop/3/bai-giao/1')
    const btn = await screen.findByRole('button', { name: 'Bắt đầu làm bài' }).catch(() => null)
    if (btn) { await waitFor(() => expect(btn).toBeEnabled()).catch(() => {}); await userEvent.click(btn) }
    expect(s.bodies).not.toContainEqual({})
  })
})

describe('làm lại từ màn kết quả bài giao', () => {
  test('chỉ các phần chưa đạt, lần lượt từng phần', async () => {
    const s = server({ done: IDS, failed: [2, 3], myStatus: 'SUBMITTED' })
    renderAt('/lop/3/bai-giao/1')
    const btn = await screen.findByRole('button', { name: 'Làm lại' })
    await waitFor(() => expect(btn).toBeEnabled())
    await userEvent.click(btn)
    await submitPart(2)
    await next()
    await submitPart(3)
    expect(s.bodies).toEqual([{ partIds: [2] }, { partIds: [3] }])
    expect(screen.getByRole('button', { name: 'Xem tổng kết' })).toBeInTheDocument()
  })

  test('mọi phần đã đạt: làm lại lần lượt cả bài', async () => {
    const s = server({ done: IDS, myStatus: 'SUBMITTED' })
    const router = renderAt('/lop/3/bai-giao/1')
    const btn = await screen.findByRole('button', { name: 'Làm lại' })
    await waitFor(() => expect(btn).toBeEnabled())
    await userEvent.click(btn)
    await waitFor(() => expect(s.bodies).toEqual([{ partIds: [1] }]))
    expect(router.state.location.state).toEqual({ forcedQueue: [1, 2, 3] })
  })

  test('mở thẳng đường dẫn kết quả của bài giao: làm lại một phần vẫn thuộc bài giao', async () => {
    const s = server({ done: IDS, failed: [1], assigned: true })
    const router = renderAt('/bai-tap/41/ket-qua/99')
    await userEvent.click(await screen.findByRole('button', { name: /Part 1/ }))
    await waitFor(() => expect(router.state.location.pathname).toBe('/lop/3/bai-giao/1/lam-bai/5'))
    expect(s.bodies).toEqual([{ partIds: [1] }])
    expect(s.selfBodies).toEqual([])
  })

  test('Xem bài đã nộp không mở popup; làm lại cả bài vẫn thuộc bài giao, không thành lượt tự học', async () => {
    const s = server({ done: IDS, failed: [1, 3], myStatus: 'SUBMITTED', assigned: true })
    const router = renderAt('/lop/3/bai-giao/1')
    await userEvent.click(await screen.findByRole('link', { name: 'Xem bài đã nộp' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Làm lại cả bài' }))
    expect(screen.queryByRole('alertdialog')).toBeNull()
    await submitPart(1)
    expect(router.state.location.pathname).toBe('/lop/3/bai-giao/1/lam-bai/5')
    await next()
    await submitPart(2)
    expect(s.bodies).toEqual([{ partIds: [1] }, { partIds: [2] }])
    expect(s.selfBodies).toEqual([])
  })
})

describe('tự học: hàng đợi khi có lượt dở của phần khác', () => {
  test('mở lại lượt cũ (không thuộc bài giao): làm lại thành lượt tự học từng phần', async () => {
    const s = server({ done: IDS, failed: [1, 3] })
    const router = renderAt('/bai-tap/41/ket-qua/99')
    await userEvent.click(await screen.findByRole('button', { name: 'Làm lại cả bài' }))
    await submitPart(1)
    expect(router.state.location.pathname).toBe('/bai-tap/41')
    await next()
    await submitPart(2)
    expect(s.selfBodies).toEqual([{ partIds: [1] }, { partIds: [2] }])
    expect(s.bodies).toEqual([])
  })

  test('attempt_in_progress trả lượt phần 3: phần 1 vừa chọn không bị bỏ khỏi hàng đợi', async () => {
    const s = server({ done: IDS, failed: [1, 2], open: 3 })
    renderAt('/bai-tap/41/ket-qua/99')
    await userEvent.click(await screen.findByRole('button', { name: 'Làm lại cả bài' }))
    await submitPart(3)
    await next()
    await waitFor(() => expect(s.selfBodies).toHaveLength(2))
    expect(s.selfBodies[1]).toEqual({ partIds: [1] })
  })

  test('tải lại trang giữa hàng đợi: location.state cũ không làm lặp phần đang làm', async () => {
    const s = server({ done: [1], open: 2 })
    const router = renderAt('/bai-giao')
    // Trình duyệt giữ history.state qua lần tải lại: hàng đợi lúc mở phần 1 là [2, 3], nay đang dở phần 2.
    await router.navigate('/bai-tap/41', { state: { forcedQueue: [2, 3] } })
    await submitPart(2)
    await next()
    await waitFor(() => expect(s.selfBodies).toHaveLength(1))
    expect(s.selfBodies[0]).toEqual({ partIds: [3] })
  })

  test('forced-parts lỗi khi tự học: không được lặng lẽ mở một lượt làm cả bài', async () => {
    const s = server({ partsFail: () => apiError(500, 'lỗi') })
    renderAt('/bai-tap/41')
    const btn = await screen.findByRole('button', { name: 'Bắt đầu' }).catch(() => null)
    if (btn) await userEvent.click(btn)
    expect(s.selfBodies).not.toContainEqual({})
  })
})
