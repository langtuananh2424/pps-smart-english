import { act, renderHook } from '@testing-library/react'
import { ApiError } from '../../lib/api'
import { RETRY_MS, useSyncedDraft } from './useSyncedDraft'

beforeEach(() => vi.useFakeTimers())
afterEach(() => vi.useRealTimers())

const wait = (ms = 2000) => act(() => vi.advanceTimersByTimeAsync(ms))

// Bản 'A' treo trên đường truyền; trả về tay điều khiển để cho nó xong.
async function start() {
  let ok!: (v: { remainingSec: number }) => void
  let fail!: (e: unknown) => void
  const send = vi.fn().mockReturnValueOnce(new Promise((res, rej) => { ok = res; fail = rej })).mockResolvedValue({ remainingSec: 60 })
  const onClosed = vi.fn()
  const h = renderHook(() => useSyncedDraft<string>({ initial: '', deadlineMs: Date.now() + 60_000, persist: () => {}, send, onClosed }))
  const type = (v: string) => act(() => h.result.current.setValue(v))
  type('A')
  await wait()
  expect(send).toHaveBeenCalledTimes(1)
  const sent = () => send.mock.calls.map((c) => c[0])
  return { ...h, type, send, sent, onClosed, ok: () => act(async () => ok({ remainingSec: 60 })), fail: (e: unknown = new Error('net')) => act(async () => fail(e)) }
}

test('đang gửi thì không gửi chồng; xong mới gửi bản mới nhất', async () => {
  const h = await start()
  h.type('B')
  await wait()
  h.type('C')
  await wait()
  expect(h.send).toHaveBeenCalledTimes(1)
  await h.ok()
  await wait()
  expect(h.sent()).toEqual(['A', 'C'])
  expect(h.result.current.status).toBe('saved')
})

test('có mạng lại giữa lúc đang lưu: xong là gửi ngay bản mới nhất', async () => {
  const h = await start()
  h.type('B')
  act(() => { window.dispatchEvent(new Event('online')) })
  expect(h.send).toHaveBeenCalledTimes(1)
  await h.ok()
  expect(h.sent()).toEqual(['A', 'B'])
})

test('gõ mỗi 300 ms suốt 60 giây, máy chủ trả lời sau 1 giây: lưu định kỳ, không gửi nối đuôi, bản cuối được lưu', async () => {
  const send = vi.fn(() => new Promise<{ remainingSec: number }>((res) => setTimeout(() => res({ remainingSec: 60 }), 1000)))
  const h = renderHook(() => useSyncedDraft<number>({ initial: 0, deadlineMs: Date.now() + 60_000, persist: () => {}, send, onClosed: () => {} }))
  for (let i = 1; i <= 200; i++) {
    act(() => h.result.current.setValue(i))
    await wait(300)
  }
  expect(send.mock.calls.length).toBeGreaterThanOrEqual(5)
  expect(send.mock.calls.length).toBeLessThanOrEqual(25)
  await wait(10_000)
  expect((send.mock.calls.at(-1) as unknown[])[0]).toBe(200)
  expect(h.result.current.status).toBe('saved')
})

test('bản đang gửi lỗi: bản mới nhất đi theo lịch thử lại, không gửi lại bản cũ', async () => {
  const h = await start()
  h.type('B')
  await wait()
  await h.fail()
  expect(h.send).toHaveBeenCalledTimes(1)
  await wait(RETRY_MS)
  expect(h.sent()).toEqual(['A', 'B'])
})

test.each(['ok', 'fail'] as const)('stop khi đang gửi (%s): không gửi thêm', async (end) => {
  const h = await start()
  h.type('B')
  await wait()
  act(() => h.result.current.stop())
  await h[end]()
  await wait(60_000)
  expect(h.send).toHaveBeenCalledTimes(1)
})

test.each(['ok', 'fail'] as const)('unmount khi đang gửi (%s): không gửi thêm', async (end) => {
  const h = await start()
  h.type('B')
  await wait()
  h.unmount()
  await h[end]()
  await wait(60_000)
  expect(h.send).toHaveBeenCalledTimes(1)
})

test('lượt đã đóng: không gửi bản chờ, có mạng lại cũng không', async () => {
  const h = await start()
  h.type('B')
  await wait()
  await h.fail(new ApiError(409, 'attempt_time_up', 'x'))
  await act(async () => { window.dispatchEvent(new Event('online')) })
  await wait(60_000)
  expect(h.send).toHaveBeenCalledTimes(1)
  expect(h.onClosed).toHaveBeenCalledTimes(1)
})
