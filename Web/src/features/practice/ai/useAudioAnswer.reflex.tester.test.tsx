import { act, renderHook } from '@testing-library/react'
import { vi } from 'vitest'
import { ApiError } from '../../../lib/api'
import { useAudioAnswer } from './useAudioAnswer'

// Tester (#28): câu phản xạ gửi reflexMs; 400 audio_too_short là im lặng (onSilent), không báo lỗi, lần sau xin quyền tải mới;
// lỗi mạng thì giữ permit để Gửi lại không mở bản nộp mới.
const api = vi.hoisted(() => ({ create: vi.fn(), upload: vi.fn(), complete: vi.fn() }))
vi.mock('../../speaking/api', async (orig) => ({ ...(await orig<typeof import('../../speaking/api')>()), createSubmission: api.create, uploadAudioWithProgress: api.upload, completeSubmission: api.complete }))
vi.mock('../../speaking/useRecorder', () => ({ useRecorder: () => ({ recording: false, elapsed: 0, level: 0, start: vi.fn(), stop: vi.fn(), error: null }) }))
vi.mock('../../speaking/wav', () => ({ toWav16k: async () => ({ wav: new Blob(['x']), seconds: 2 }) }))

beforeEach(() => {
  api.create.mockReset().mockResolvedValue({ submissionId: 41 })
  api.upload.mockReset().mockResolvedValue(undefined)
  api.complete.mockReset()
  globalThis.URL.createObjectURL = vi.fn(() => 'blob:x')
  globalThis.URL.revokeObjectURL = vi.fn()
})

function setup(reflexMs: number | null) {
  const cb = { onSent: vi.fn(), onSilent: vi.fn(), onQuota: vi.fn() }
  const r = renderHook(() => useAudioAnswer({ questionId: 1, attemptId: 5, maxSeconds: 20, reflexMs: () => reflexMs, ...cb }))
  return { r, cb }
}

test('gửi reflexMs đo được khi xác nhận bản ghi', async () => {
  api.complete.mockResolvedValue({ submissionId: 41 })
  const { r, cb } = setup(1234)
  await act(() => r.result.current.convert(new Blob(['a'])))
  await act(() => r.result.current.send())
  expect(api.complete).toHaveBeenCalledWith(41, 1234)
  expect(cb.onSent).toHaveBeenCalledWith(41)
})

test('audio_too_short: gọi onSilent, không hiện lỗi; lần gửi sau xin quyền tải mới', async () => {
  api.complete.mockRejectedValueOnce(new ApiError(400, 'audio_too_short', 'ngắn'))
  const { r, cb } = setup(null)
  await act(() => r.result.current.convert(new Blob(['a'])))
  await act(() => r.result.current.send())
  expect(cb.onSilent).toHaveBeenCalledTimes(1)
  expect(cb.onSent).not.toHaveBeenCalled()
  expect(r.result.current.error).toBeNull()
  api.complete.mockResolvedValue({ submissionId: 42 })
  await act(() => r.result.current.send())
  expect(api.create).toHaveBeenCalledTimes(2)
})

test('lỗi mạng: báo lỗi, giữ permit; Gửi lại không mở bản nộp mới', async () => {
  api.complete.mockRejectedValueOnce(new TypeError('Failed to fetch'))
  const { r, cb } = setup(800)
  await act(() => r.result.current.convert(new Blob(['a'])))
  await act(() => r.result.current.send())
  expect(r.result.current.error).not.toBeNull()
  api.complete.mockResolvedValue({ submissionId: 41 })
  await act(() => r.result.current.send())
  expect(api.create).toHaveBeenCalledTimes(1)
  expect(cb.onSent).toHaveBeenCalledWith(41)
})

test('bấm gửi hai lần liền chỉ tạo một bản nộp', async () => {
  let release!: () => void
  api.upload.mockReturnValue(new Promise<void>((ok) => { release = ok }))
  api.complete.mockResolvedValue({ submissionId: 41 })
  const { r } = setup(800)
  await act(() => r.result.current.convert(new Blob(['a'])))
  await act(async () => {
    const a = r.result.current.send()
    const b = r.result.current.send()
    release()
    await Promise.all([a, b])
  })
  expect(api.create).toHaveBeenCalledTimes(1)
  expect(api.complete).toHaveBeenCalledTimes(1)
})
