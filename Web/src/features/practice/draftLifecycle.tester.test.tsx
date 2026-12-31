import { act, renderHook, screen, within } from '@testing-library/react'
import { StrictMode } from 'react'
import { setAccessToken } from '../../lib/api'
import { auth, json, renderAt } from '../../testUtils'
import { RETRY_MS, useSyncedDraft } from '../placement/useSyncedDraft'
import type { Answers, Bank } from './types'
import { useDraft } from './useDraft'

// #301 mục 6: vòng đời của hai hook lưu nháp qua fetch thật: StrictMode, mất mạng rồi có lại, gõ liên tục, nộp khi đang lưu.
afterEach(() => {
  vi.useRealTimers()
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
})

const wait = (ms: number) => act(() => vi.advanceTimersByTimeAsync(ms))
const pick = (n: number) => ({ 1: { choiceId: n } }) as unknown as Answers

// Máy chủ giả trả lời sau rtt ms; ghi lại thân đã nhận và số yêu cầu chạy cùng lúc.
function server(rtt: number, reply: () => Response = () => new Response('{"remainingSec":60}')) {
  const s = { bodies: [] as string[], active: 0, peak: 0 }
  vi.stubGlobal('fetch', async (_: string, init: RequestInit) => {
    s.bodies.push(String(init.body))
    s.peak = Math.max(s.peak, ++s.active)
    await new Promise((r) => setTimeout(r, rtt))
    s.active--
    return reply()
  })
  return s
}

test('useDraft trong StrictMode: vẫn lưu được sau khi effect chạy lại, không gửi chồng', async () => {
  vi.useFakeTimers()
  const s = server(300)
  const h = renderHook(({ a }) => useDraft(1, a, true), { initialProps: { a: pick(0) }, wrapper: StrictMode })
  await wait(5000)
  const before = s.bodies.length
  h.rerender({ a: pick(2) })
  await wait(3000)
  expect(s.bodies.length).toBe(before + 1)
  expect(s.bodies.at(-1)).toContain('"choiceId":2')
  expect(s.peak).toBe(1)
  expect(h.result.current.status).toBe('saved')
})

test('useSyncedDraft trong StrictMode với bản chờ trên máy: mount hai lần chỉ gửi một yêu cầu, sửa tiếp vẫn lưu', async () => {
  vi.useFakeTimers()
  const send = vi.fn(() => new Promise<{ remainingSec: number }>((r) => setTimeout(() => r({ remainingSec: 60 }), 300)))
  const h = renderHook(() => useSyncedDraft<string>({ initial: 'A', pending: true, deadlineMs: Date.now() + 60_000, persist: () => {}, send, onClosed: () => {} }), { wrapper: StrictMode })
  await wait(1000)
  expect(send).toHaveBeenCalledTimes(1)
  act(() => h.result.current.setValue('B'))
  await wait(3000)
  expect(send.mock.calls.map((c) => (c as unknown[])[0])).toEqual(['A', 'B'])
  expect(h.result.current.status).toBe('saved')
})

test('useDraft: mất mạng giữa lúc đang gửi rồi có lại nhiều lần: một yêu cầu mỗi lúc, bản cuối tới máy chủ', async () => {
  vi.useFakeTimers()
  let up = false
  const s = server(500, () => {
    if (!up) throw new TypeError('Failed to fetch')
    return new Response('{}')
  })
  const h = renderHook(({ a }) => useDraft(1, a, true), { initialProps: { a: pick(0) } })
  h.rerender({ a: pick(1) })
  await wait(2100)
  h.rerender({ a: pick(2) })
  for (let i = 0; i < 5; i++) window.dispatchEvent(new Event('online')) // mạng chập chờn
  await wait(600)
  up = true
  for (let i = 0; i < 5; i++) window.dispatchEvent(new Event('online'))
  await wait(3000)
  expect(s.peak).toBe(1)
  expect(s.bodies.at(-1)).toContain('"choiceId":2')
  expect(h.result.current.status).toBe('saved')
  const n = s.bodies.length
  await wait(120_000)
  expect(s.bodies.length).toBe(n) // không còn hẹn thử lại sót
})

test('useSyncedDraft: offline thì không gửi; có mạng lại gửi đúng một lần bản mới nhất', async () => {
  vi.useFakeTimers()
  const net = vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(false)
  const send = vi.fn().mockResolvedValue({ remainingSec: 60 })
  const h = renderHook(() => useSyncedDraft<string>({ initial: '', deadlineMs: Date.now() + 60_000, persist: () => {}, send, onClosed: () => {} }))
  act(() => h.result.current.setValue('A'))
  await wait(2000)
  act(() => h.result.current.setValue('B'))
  await wait(RETRY_MS * 2)
  expect(send).not.toHaveBeenCalled()
  expect(h.result.current.status).toBe('offline')
  net.mockReturnValue(true)
  await act(async () => { window.dispatchEvent(new Event('online')); window.dispatchEvent(new Event('online')) })
  await wait(RETRY_MS * 2)
  expect(send.mock.calls).toEqual([['B']])
})

// Gõ không ngừng trên máy chủ chậm: vòng gửi nối tiếp chỉ bị chặn bởi thời gian trả lời, không được gửi chồng.
test('useDraft: gõ liên tục 60 giây, máy chủ trả lời sau 1 giây: không quá một yêu cầu mỗi giây', async () => {
  vi.useFakeTimers()
  const s = server(1000)
  const h = renderHook(({ a }) => useDraft(1, a, true), { initialProps: { a: pick(0) } })
  h.rerender({ a: pick(1) })
  await wait(2000)
  for (let i = 0; i < 200; i++) {
    h.rerender({ a: pick(i + 2) })
    await wait(300)
  }
  expect(s.peak).toBe(1)
  expect(s.bodies.length).toBeLessThanOrEqual(61)
})

test('nộp bài khi nháp còn đang lưu: nháp về sau bị 409 không hiện lỗi, không nộp lần hai', async () => {
  setAccessToken('t')
  const mcq = (id: number) => ({ id, type: 'CHOICE_ONE', prompt: 'Chọn ' + id, payload: {}, choices: [{ id: id * 10, label: 'A', content: 'x' }, { id: id * 10 + 1, label: 'B', content: 'y' }] })
  const bank = { id: 7, title: 'Bộ 1', lessonId: 1, isTrial: false, mode: 'PRACTICE', timeLimitSec: null, questions: [mcq(1)] } as unknown as Bank
  let failDraft: (() => void) | undefined
  const submits: unknown[] = []
  const drafts: unknown[] = []
  const routes: Record<string, () => Response> = {
    '/api/auth/refresh': () => json(200, auth),
    '/api/banks/7': () => json(200, bank),
    '/api/me/attempts?bankId=7&open=true&limit=1': () => json(200, { data: [{ id: 9, bankId: 7, startedAt: 'x' }] }),
    '/api/attempts/9/progress': () => json(200, { attemptId: 9, paused: false }),
  }
  vi.stubGlobal('fetch', async (url: string, init?: RequestInit) => {
    if (url === '/api/attempts/9/draft') {
      drafts.push(init?.body)
      return new Promise<Response>((r) => { failDraft = () => r(json(409, { error: { code: 'attempt_already_submitted', message: 'Lượt đã nộp' } })) })
    }
    if (url === '/api/attempts/9/submit') {
      submits.push(init?.body)
      return json(200, { id: 9, bankId: 7, startedAt: '2026-11-17T00:00:00Z', submittedAt: '2026-11-17T00:10:00Z', score: 1, maxScore: 1, results: [{ questionId: 1, isCorrect: true, correctAnswer: { choiceId: 10 } }], pendingJobs: [] })
    }
    return routes[url]?.() ?? json(404)
  })
  renderAt('/bai-tap/7')
  const option = (await screen.findAllByRole('radio'))[0]
  option.click()
  await vi.waitFor(() => expect(drafts).toHaveLength(1), { timeout: 4000 })
  screen.getAllByRole('button', { name: 'Nộp bài' })[0].click()
  const dialog = screen.queryByRole('alertdialog') ?? (await screen.findByRole('alertdialog'))
  within(dialog).getByRole('button', { name: 'Nộp bài' }).click()
  await vi.waitFor(() => expect(submits).toHaveLength(1))
  await screen.findByRole('button', { name: 'Làm lại' })
  await act(async () => failDraft!())
  await act(() => new Promise((r) => setTimeout(r, 2500)))
  expect(submits).toHaveLength(1)
  expect(drafts).toHaveLength(1)
  expect(screen.queryByText('Lượt đã nộp')).not.toBeInTheDocument()
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()
}, 15_000)

// Nhịp chờ 2 giây giữa hai lần tự lưu: máy chủ trả lời chậm (rtt) và người làm đã sửa thêm trong lúc gửi.
async function inPause(s: ReturnType<typeof server>, onClosed?: (code: string) => void) {
  const h = renderHook(({ a }) => useDraft(1, a, true, onClosed), { initialProps: { a: pick(0) } })
  h.rerender({ a: pick(1) })
  await wait(2000) // yêu cầu đầu bay đi
  await wait(2500)
  h.rerender({ a: pick(2) }) // sửa khi đang gửi
  await wait(600) // yêu cầu đầu về (rtt 3000), vào nhịp chờ
  expect(s.bodies).toHaveLength(1)
  expect(s.active).toBe(0)
  return h
}

test('nhịp chờ: rời màn gửi ngay bản cuối bằng keepalive, sau đó im', async () => {
  vi.useFakeTimers()
  const s = server(3000)
  const h = await inPause(s)
  h.unmount()
  await wait(60_000)
  expect(s.bodies).toHaveLength(2)
  expect(s.bodies[1]).toContain('"choiceId":2')
})

test('nhịp chờ: đóng tab gửi bản cuối', async () => {
  vi.useFakeTimers()
  const s = server(3000)
  await inPause(s)
  window.dispatchEvent(new Event('pagehide'))
  expect(s.bodies.at(-1)).toContain('"choiceId":2')
})

test('nhịp chờ: nộp bài rồi (discard) thì không gửi thêm nháp nào, kể cả khi có mạng lại hay rời màn', async () => {
  vi.useFakeTimers()
  const s = server(3000)
  const h = await inPause(s)
  h.result.current.discard()
  window.dispatchEvent(new Event('online'))
  await wait(30_000)
  h.unmount()
  await wait(30_000)
  expect(s.bodies).toHaveLength(1)
})

test('nhịp chờ: flush gửi ngay và lời hứa chỉ xong khi bản cuối đã tới máy chủ', async () => {
  vi.useFakeTimers()
  const s = server(3000)
  const h = await inPause(s)
  let done = false
  void h.result.current.flush().then(() => (done = true))
  await wait(0)
  expect(s.bodies.at(-1)).toContain('"choiceId":2')
  expect(done).toBe(false)
  await wait(3000)
  expect(done).toBe(true)
  await wait(30_000)
  expect(s.bodies).toHaveLength(2) // hẹn giờ của nhịp chờ không gửi lặp
})

test('nhịp chờ: hết giờ ở lần lưu sau báo đúng một lần rồi ngừng hẳn', async () => {
  vi.useFakeTimers()
  let n = 0
  const s = server(3000, () => (++n === 1 ? new Response('{}') : json(409, { error: { code: 'attempt_time_up', message: 'Hết giờ' } })))
  const closed = vi.fn()
  const h = await inPause(s, closed)
  await wait(6000)
  expect(closed.mock.calls).toEqual([['attempt_time_up']])
  h.rerender({ a: pick(3) })
  window.dispatchEvent(new Event('online'))
  await wait(30_000)
  h.unmount()
  expect(s.bodies).toHaveLength(2)
})

test('nhịp chờ: mất mạng rồi có lại gửi ngay bản mới nhất, không gửi lặp', async () => {
  vi.useFakeTimers()
  const s = server(3000)
  const h = await inPause(s)
  h.rerender({ a: pick(3) })
  window.dispatchEvent(new Event('online'))
  window.dispatchEvent(new Event('online'))
  await wait(30_000)
  expect(s.peak).toBe(1)
  expect(s.bodies).toHaveLength(2)
  expect(s.bodies[1]).toContain('"choiceId":3')
  expect(h.result.current.status).toBe('saved')
})

function syncedInPause(rtt = 3000) {
  const send = vi.fn((_: string) => new Promise<{ remainingSec: number }>((r) => setTimeout(() => r({ remainingSec: 60 }), rtt)))
  const persist = vi.fn()
  const h = renderHook(() => useSyncedDraft<string>({ initial: '', deadlineMs: Date.now() + 60_000, persist, send, onClosed: () => {} }))
  const pause = async () => {
    act(() => h.result.current.setValue('A'))
    await wait(4500)
    act(() => h.result.current.setValue('B'))
    await wait(600)
    expect(send).toHaveBeenCalledTimes(1)
  }
  return { h, send, persist, pause }
}

test('useSyncedDraft, nhịp chờ: nộp (stop) hoặc rời màn thì không gửi thêm; bản cuối còn trên máy và được đánh dấu chưa gửi', async () => {
  vi.useFakeTimers()
  for (const end of ['stop', 'unmount'] as const) {
    const { h, send, persist, pause } = syncedInPause()
    await pause()
    expect(persist.mock.calls.at(-1)).toEqual(['B', expect.any(Number), true])
    if (end === 'stop') h.result.current.stop()
    else h.unmount()
    window.dispatchEvent(new Event('online'))
    await wait(30_000)
    expect(send).toHaveBeenCalledTimes(1)
    h.unmount()
  }
})

test('useSyncedDraft, nhịp chờ: có mạng lại gửi ngay bản cuối đúng một lần', async () => {
  vi.useFakeTimers()
  const { h, send, persist, pause } = syncedInPause()
  await pause()
  window.dispatchEvent(new Event('online'))
  await wait(30_000)
  expect(send.mock.calls.map((c) => c[0])).toEqual(['A', 'B'])
  expect(persist.mock.calls.at(-1)).toEqual(['B', expect.any(Number), false])
  expect(h.result.current.status).toBe('saved')
})
