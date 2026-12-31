import { useCallback, useEffect, useRef, useState } from 'react'
import { ApiError } from '../../lib/api'
import { DRAFT_DELAY_MS, draftDelay, type DraftStatus } from '../practice/useDraft'
import { isNetworkError } from './api'

export const RETRY_MS = 10_000
const RETRY_SUBMIT_MS = 5000

// Chờ sự kiện 'online' hoặc một nhịp ngắn (navigator.onLine không tin cậy hoàn toàn).
export const untilOnline = () =>
  new Promise<void>((resolve) => {
    const t = setTimeout(done, RETRY_SUBMIT_MS)
    function done() {
      clearTimeout(t)
      window.removeEventListener('online', done)
      resolve()
    }
    window.addEventListener('online', done)
  })

export const isClosedError = (e: unknown) => e instanceof ApiError && (e.code === 'attempt_time_up' || e.code === 'attempt_already_submitted')
// Một phần của lượt làm bằng link: máy chủ đã nộp theo nháp hoặc đã sang phần khác.
export const isStepClosed = (e: unknown) => isClosedError(e) || (e instanceof ApiError && e.code === 'placement_step_closed')

export interface SyncedOptions<T> {
  initial: T
  deadlineMs: number
  pending?: boolean // bản trên máy chưa gửi được: gửi ngay khi mở
  persist: (value: T, deadlineMs: number, pending: boolean) => void
  send: (value: T) => Promise<{ remainingSec: number }>
  onClosed: (e: unknown) => void // server không nhận nữa: ngừng gửi
  isClosed?: (e: unknown) => boolean
}

// D-89: mỗi thay đổi lưu ngay vào máy; gửi nháp lên server sau 2 giây không đổi và khi có mạng lại.
// Mất mạng thì vẫn làm tiếp, trạng thái 'offline'.
export function useSyncedDraft<T>(options: SyncedOptions<T>) {
  const opts = useRef(options)
  opts.current = options
  const [value, setState] = useState<T>(options.initial)
  const [status, setStatus] = useState<DraftStatus>('idle')
  const [deadlineMs, setDeadlineMs] = useState(options.deadlineMs)
  const latest = useRef({ value, deadlineMs })
  const dirty = useRef(!!options.pending)
  const timer = useRef<ReturnType<typeof setTimeout>>(undefined)

  const sending = useRef<Promise<void>>(undefined)
  const stops = useRef(0)
  const over = useRef(false) // máy chủ không nhận nữa
  const mounted = useRef(true)
  const since = useRef<number>(undefined)
  const urgent = useRef(false) // flush() được gọi: gửi tiếp ngay, không đợi độ trễ

  // Máy chủ thay cả nháp, không có số thứ tự: chỉ một yêu cầu đang chạy để bản cũ không tới sau bản mới.
  const save = useCallback((): Promise<void> => {
    const run = async () => {
      clearTimeout(timer.current)
      while (dirty.current && !over.current && mounted.current) {
        if (!navigator.onLine) return setStatus('offline') // sự kiện 'online' sẽ gọi lại
        dirty.current = false
        urgent.current = false
        since.current = undefined
        setStatus('saving')
        const gen = stops.current
        try {
          const { remainingSec } = await opts.current.send(latest.current.value)
          const ms = Date.now() + remainingSec * 1000
          latest.current.deadlineMs = ms
          setDeadlineMs(ms)
          opts.current.persist(latest.current.value, ms, dirty.current)
          setStatus(dirty.current ? 'saving' : 'saved')
          if (dirty.current && !urgent.current) {
            // Gửi nối đuôi ngay sẽ thành vòng liên tục khi máy chủ chậm mà người làm còn gõ.
            clearTimeout(timer.current)
            if (mounted.current) timer.current = setTimeout(() => void save(), DRAFT_DELAY_MS)
            return
          }
        } catch (e) {
          if (gen === stops.current) dirty.current = true // đã stop thì không gửi lại bản lỗi
          if ((opts.current.isClosed ?? isClosedError)(e)) {
            over.current = true
            return opts.current.onClosed(e)
          }
          setStatus(isNetworkError(e) ? 'offline' : 'failed')
          clearTimeout(timer.current)
          if (dirty.current && mounted.current) timer.current = setTimeout(() => void save(), RETRY_MS)
          return
        }
      }
    }
    return (sending.current ??= run().finally(() => (sending.current = undefined)))
  }, [])

  // Chủ động lưu (mở lại có bản chờ, có mạng lại).
  const flush = useCallback(() => {
    urgent.current = true
    return save()
  }, [save])

  const setValue = useCallback(
    (next: T) => {
      latest.current.value = next
      setState(next)
      dirty.current = true
      opts.current.persist(next, latest.current.deadlineMs, true)
      clearTimeout(timer.current)
      timer.current = setTimeout(() => void save(), draftDelay((since.current ??= Date.now())))
    },
    [save],
  )

  useEffect(() => {
    const online = () => void flush()
    window.addEventListener('online', online)
    return () => window.removeEventListener('online', online)
  }, [flush])
  useEffect(() => {
    mounted.current = true
    if (dirty.current) void flush()
    return () => {
      mounted.current = false
      clearTimeout(timer.current)
    }
  }, [flush])

  // Sau khi nộp: không gửi thêm nháp vào lượt đã đóng.
  const stop = useCallback(() => {
    dirty.current = false
    stops.current++
    clearTimeout(timer.current)
  }, [])

  const getValue = useCallback(() => latest.current.value, [])

  return { value, setValue, getValue, status, deadlineMs, stop }
}
