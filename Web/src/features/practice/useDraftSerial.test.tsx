import { act, renderHook } from '@testing-library/react'
import { useDraft } from './useDraft'

const saveDraft = vi.fn()
const saveDraftOnLeave = vi.fn()
vi.mock('./api', () => ({ saveDraft: (...a: unknown[]) => saveDraft(...a), saveDraftOnLeave: (...a: unknown[]) => saveDraftOnLeave(...a) }))

beforeEach(() => vi.useFakeTimers())
afterEach(() => {
  vi.useRealTimers()
  saveDraft.mockReset()
  saveDraftOnLeave.mockReset()
})

const A = { 1: { choiceId: 1 } }
const B = { 1: { choiceId: 2 } }
const C = { 1: { choiceId: 3 } }
const wait = (ms = 2000) => act(() => vi.advanceTimersByTimeAsync(ms))

// Bản A treo trên đường truyền; trả về tay điều khiển để cho nó xong.
async function start() {
  let ok!: (v: unknown) => void
  let fail!: (e: unknown) => void
  saveDraft.mockReturnValueOnce(new Promise((res, rej) => { ok = res; fail = rej })).mockResolvedValue({})
  const h = renderHook(({ a }) => useDraft(1, a, true), { initialProps: { a: {} as never } })
  const type = (a: object) => h.rerender({ a: a as never })
  type(A)
  await wait()
  expect(saveDraft).toHaveBeenCalledTimes(1)
  return { ...h, type, ok: () => act(async () => ok({})), fail: (e: unknown = new Error('net')) => act(async () => fail(e)) }
}

test('đang gửi thì không gửi chồng; xong mới gửi bản mới nhất', async () => {
  const h = await start()
  h.type(B)
  await wait()
  h.type(C)
  await wait()
  expect(saveDraft).toHaveBeenCalledTimes(1)
  let done = false
  act(() => { void h.result.current.flush().then(() => { done = true }) })
  await wait(0)
  expect(done).toBe(false)
  expect(h.result.current.status).toBe('saving')
  await h.ok()
  expect(saveDraft.mock.calls.map((c) => c[1])).toEqual([A, C])
  expect(done).toBe(true)
  expect(h.result.current.status).toBe('saved')
})

test('tự lưu xong mà còn thay đổi thì đợi đủ độ trễ rồi mới gửi', async () => {
  const h = await start()
  h.type(B)
  await h.ok()
  await wait(1999)
  expect(saveDraft).toHaveBeenCalledTimes(1)
  await wait(1)
  expect(saveDraft.mock.calls.map((c) => c[1])).toEqual([A, B])
})

test('flush giữa lúc đang lưu: xong sau khi gửi bản mới nhất, thay đổi sau đó không bị gửi nối đuôi', async () => {
  const h = await start()
  h.type(B)
  let done = false
  act(() => { void h.result.current.flush().then(() => { done = true }) })
  let okB!: (v: unknown) => void
  saveDraft.mockReturnValueOnce(new Promise((res) => { okB = res }))
  await h.ok()
  expect(done).toBe(false)
  h.type(C)
  await act(async () => okB({}))
  expect(done).toBe(true)
  expect(saveDraft).toHaveBeenCalledTimes(2)
  await wait()
  expect(saveDraft.mock.calls.map((c) => c[1])).toEqual([A, B, C])
})

test('gõ mỗi 300 ms suốt 60 giây, máy chủ trả lời sau 1 giây: lưu định kỳ, không gửi nối đuôi, bản cuối được lưu', async () => {
  saveDraft.mockImplementation(() => new Promise((res) => setTimeout(res, 1000)))
  const h = renderHook(({ a }) => useDraft(1, a, true), { initialProps: { a: {} as never } })
  for (let i = 1; i <= 200; i++) {
    h.rerender({ a: { 1: { choiceId: i } } as never })
    await wait(300)
  }
  expect(saveDraft.mock.calls.length).toBeGreaterThanOrEqual(5)
  expect(saveDraft.mock.calls.length).toBeLessThanOrEqual(25)
  await wait(10_000)
  expect(saveDraft.mock.calls.at(-1)![1]).toEqual({ 1: { choiceId: 200 } })
  expect(h.result.current.status).toBe('saved')
})

test('bản đang gửi lỗi: bản mới nhất đi theo lịch thử lại, không gửi lại bản cũ', async () => {
  const h = await start()
  h.type(B)
  await wait()
  await h.fail()
  expect(saveDraft).toHaveBeenCalledTimes(1)
  await wait()
  expect(saveDraft.mock.calls.map((c) => c[1])).toEqual([A, B])
})

test.each(['ok', 'fail'] as const)('discard khi đang gửi (%s): không gửi thêm', async (end) => {
  const h = await start()
  h.type(B)
  await wait()
  act(() => h.result.current.discard())
  await h[end]()
  await wait(60_000)
  expect(saveDraft).toHaveBeenCalledTimes(1)
})

test.each(['ok', 'fail'] as const)('rời màn khi đang gửi (%s): gửi bản mới nhất một lần qua leave rồi thôi', async (end) => {
  const h = await start()
  h.type(B)
  h.unmount()
  expect(saveDraftOnLeave.mock.calls.map((c) => c[1])).toEqual([B])
  await h[end]()
  await wait(60_000)
  expect(saveDraft).toHaveBeenCalledTimes(1)
})

test('lượt đã đóng khi đang gửi: không gửi bản chờ', async () => {
  const h = await start()
  h.type(B)
  await wait()
  await h.fail(Object.assign(new Error('x'), { code: 'attempt_time_up' }))
  await act(async () => { window.dispatchEvent(new Event('online')) })
  await wait(60_000)
  expect(saveDraft).toHaveBeenCalledTimes(1)
})
