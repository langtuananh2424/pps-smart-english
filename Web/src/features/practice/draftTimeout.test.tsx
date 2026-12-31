import { act, renderHook } from '@testing-library/react'
import { saveDraft as savePlacement, saveStep } from '../placement/api'
import { useSyncedDraft } from '../placement/useSyncedDraft'
import { saveDraft } from './api'
import { useDraft } from './useDraft'

beforeEach(() => {
  vi.useFakeTimers()
  // Thời hạn thật chạy ngoài đồng hồ giả.
  vi.spyOn(AbortSignal, 'timeout').mockImplementation((ms) => {
    const c = new AbortController()
    setTimeout(() => c.abort(new DOMException('timeout', 'TimeoutError')), ms)
    return c.signal
  })
})
afterEach(() => {
  vi.useRealTimers()
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
})

const wait = (ms: number) => act(() => vi.advanceTimersByTimeAsync(ms))

// Yêu cầu đầu treo tới khi signal ngắt; các yêu cầu sau thành công.
function stubFetch() {
  const fetch = vi.fn((_url: string, init: RequestInit) =>
    fetch.mock.calls.length === 1
      ? new Promise<Response>((_, reject) => init.signal?.addEventListener('abort', () => reject(init.signal!.reason)))
      : Promise.resolve(new Response('{"remainingSec":60}')))
  vi.stubGlobal('fetch', fetch)
  return { fetch, bodies: () => fetch.mock.calls.map((c) => c[1].body as string) }
}

test('useDraft: yêu cầu treo bị ngắt theo thời hạn thì lần thử lại gửi bản mới nhất', async () => {
  const net = stubFetch()
  const h = renderHook(({ a }) => useDraft(1, a, true), { initialProps: { a: {} as never } })
  h.rerender({ a: { 1: { choiceId: 1 } } as never })
  await wait(2000)
  h.rerender({ a: { 1: { choiceId: 2 } } as never })
  await wait(14_000)
  expect(net.fetch).toHaveBeenCalledTimes(1)
  await wait(1000 + 2000) // hết thời hạn rồi tới nhịp thử lại
  expect(net.fetch).toHaveBeenCalledTimes(2)
  expect(net.bodies()[1]).toContain('"choiceId":2')
  expect(h.result.current.status).toBe('saved')
})

test.each([
  ['cả đề', (v: string) => savePlacement(1, { 1: { text: v } as never })],
  ['từng phần (Writing)', (v: string) => saveStep(1, 'WRITING', [{ questionId: 1, text: v }])],
])('useSyncedDraft %s: hết thời hạn như lỗi mạng, thử lại gửi bản mới nhất', async (_, send) => {
  const net = stubFetch()
  const h = renderHook(() => useSyncedDraft<string>({ initial: '', deadlineMs: Date.now() + 60_000, persist: () => {}, send, onClosed: () => {} }))
  act(() => h.result.current.setValue('A'))
  await wait(2000)
  act(() => h.result.current.setValue('B'))
  await wait(15_000)
  expect(h.result.current.status).toBe('offline')
  expect(net.fetch).toHaveBeenCalledTimes(1)
  await wait(10_000)
  expect(net.fetch).toHaveBeenCalledTimes(2)
  expect(net.bodies()[1]).toContain('"text":"B"')
  expect(h.result.current.status).toBe('saved')
})

test.each([
  ['practice', () => saveDraft(1, {})],
  ['placement', () => savePlacement(1, {}, 't')],
  ['placement step', () => saveStep(1, 'WRITING', [], 't')],
])('yêu cầu lưu nháp %s có thời hạn 15 giây', async (_, call) => {
  const fetch = vi.fn().mockResolvedValue(new Response('{}'))
  vi.stubGlobal('fetch', fetch)
  await call()
  expect(AbortSignal.timeout).toHaveBeenCalledWith(15_000)
  expect(fetch.mock.calls[0][1].signal).toBeInstanceOf(AbortSignal)
})
