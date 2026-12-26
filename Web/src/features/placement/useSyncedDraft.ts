import { useCallback, useEffect, useRef, useState } from 'react'
import { ApiError } from '../../lib/api'
import { DRAFT_DELAY_MS, type DraftStatus } from '../practice/useDraft'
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

  const flush = useCallback(async () => {
    clearTimeout(timer.current)
    if (!dirty.current) return
    if (!navigator.onLine) return setStatus('offline') // sự kiện 'online' sẽ gọi lại
    dirty.current = false
    setStatus('saving')
    try {
      const { remainingSec } = await opts.current.send(latest.current.value)
      const ms = Date.now() + remainingSec * 1000
      latest.current.deadlineMs = ms
      setDeadlineMs(ms)
      opts.current.persist(latest.current.value, ms, dirty.current)
      setStatus(dirty.current ? 'saving' : 'saved')
    } catch (e) {
      dirty.current = true
      if ((opts.current.isClosed ?? isClosedError)(e)) return opts.current.onClosed(e)
      setStatus(isNetworkError(e) ? 'offline' : 'failed')
      timer.current = setTimeout(() => void flush(), RETRY_MS)
    }
  }, [])

  const setValue = useCallback(
    (next: T) => {
      latest.current.value = next
      setState(next)
      dirty.current = true
      opts.current.persist(next, latest.current.deadlineMs, true)
      clearTimeout(timer.current)
      timer.current = setTimeout(() => void flush(), DRAFT_DELAY_MS)
    },
    [flush],
  )

  useEffect(() => {
    const online = () => void flush()
    window.addEventListener('online', online)
    return () => window.removeEventListener('online', online)
  }, [flush])
  useEffect(() => {
    if (dirty.current) void flush()
    return () => clearTimeout(timer.current)
  }, [flush])

  // Sau khi nộp: không gửi thêm nháp vào lượt đã đóng.
  const stop = useCallback(() => {
    dirty.current = false
    clearTimeout(timer.current)
  }, [])

  const getValue = useCallback(() => latest.current.value, [])

  return { value, setValue, getValue, status, deadlineMs, stop }
}
