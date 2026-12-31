import { useCallback, useEffect, useRef, useState } from 'react'
import { saveDraft, saveDraftOnLeave } from './api'
import type { Answers } from './types'

export type DraftStatus = 'idle' | 'saving' | 'saved' | 'failed' | 'offline'
export const DRAFT_DELAY_MS = 2000
const MAX_RETRIES = 4 // thử lại 2s, 4s, 8s, 16s rồi chờ lần đổi đáp án kế tiếp
const DRAFT_MAX_WAIT_MS = 10_000

// Gõ không ngừng thì độ trễ cứ bị đặt lại: chặn trần tính từ thay đổi đầu tiên chưa gửi (since).
export const draftDelay = (since: number) => Math.max(0, Math.min(DRAFT_DELAY_MS, since + DRAFT_MAX_WAIT_MS - Date.now()))

// Tự lưu nháp sau 2 giây không đổi, và lúc rời trang. Lỗi lưu không chặn làm bài.
// Nơi dùng phải đặt key theo attemptId: đổi attemptId khi hook còn sống sẽ gửi đáp án vào lượt cũ.
export function useDraft(attemptId: number, answers: Answers, enabled: boolean, onClosed?: (code: string) => void) {
  const [status, setStatus] = useState<DraftStatus>('idle')
  const latest = useRef(answers)
  const dirty = useRef(false)
  const first = useRef(true)
  const fails = useRef(0)
  const over = useRef(false) // lượt đã đóng (hết giờ/đã nộp): không lưu nữa
  const retryTimer = useRef<ReturnType<typeof setTimeout>>(undefined)
  const closed = useRef(onClosed)
  closed.current = onClosed
  const sending = useRef<Promise<void>>(undefined)
  const discards = useRef(0)
  const mounted = useRef(true)
  const since = useRef<number>(undefined)
  const urgent = useRef(false) // flush() được gọi: gửi tiếp ngay, không đợi độ trễ

  // Máy chủ thay cả nháp, không có số thứ tự: chỉ một yêu cầu đang chạy để bản cũ không tới sau bản mới.
  const save = useCallback((): Promise<void> => {
    const run = async () => {
      while (dirty.current && !over.current && mounted.current) {
        dirty.current = false
        urgent.current = false
        since.current = undefined
        clearTimeout(retryTimer.current)
        setStatus('saving')
        const gen = discards.current
        try {
          await saveDraft(attemptId, latest.current)
          fails.current = 0
          if (!dirty.current) setStatus('saved')
          else if (!urgent.current) {
            // Gửi nối đuôi ngay sẽ thành vòng liên tục khi máy chủ chậm mà người làm còn gõ.
            if (mounted.current) retryTimer.current = setTimeout(save, DRAFT_DELAY_MS)
            return
          }
        } catch (e) {
          const code = (e as { code?: string }).code
          const closedNow = code === 'attempt_time_up' || code === 'attempt_already_submitted'
          if (closedNow) {
            over.current = true
            closed.current?.(code)
          } else if (gen === discards.current) dirty.current = true // đã bỏ nháp thì không gửi lại bản lỗi
          setStatus(navigator.onLine ? 'failed' : 'offline')
          if (dirty.current && !over.current && mounted.current && fails.current < MAX_RETRIES)
            retryTimer.current = setTimeout(save, DRAFT_DELAY_MS * 2 ** fails.current++)
          return
        }
      }
    }
    return (sending.current ??= run().finally(() => (sending.current = undefined)))
  }, [attemptId])

  // Chủ động lưu: lời hứa xong khi bản tại lúc gọi đã gửi (hoặc lỗi).
  const flush = useCallback(() => {
    urgent.current = true
    return save()
  }, [save])

  useEffect(() => {
    latest.current = answers
    // Lần render đầu là nháp vừa nạp từ server, chưa có gì để lưu.
    if (first.current) {
      first.current = false
      return
    }
    if (!enabled) return
    dirty.current = true
    fails.current = 0
    const t = setTimeout(save, draftDelay((since.current ??= Date.now())))
    return () => clearTimeout(t)
  }, [answers, enabled, save])

  useEffect(() => {
    const leave = () => {
      if (dirty.current && !over.current) saveDraftOnLeave(attemptId, latest.current)
    }
    window.addEventListener('pagehide', leave)
    mounted.current = true
    return () => {
      mounted.current = false
      clearTimeout(retryTimer.current)
      window.removeEventListener('pagehide', leave)
      leave() // rời màn trong ứng dụng (đổi route)
    }
  }, [attemptId])

  // Đã dừng thử lại hoặc đang offline: có mạng lại thì lưu ngay.
  useEffect(() => {
    const online = () => {
      if (!dirty.current) return
      fails.current = 0
      void flush()
    }
    window.addEventListener('online', online)
    return () => window.removeEventListener('online', online)
  }, [flush])

  // Sau khi nộp: bỏ nháp chưa lưu để không gửi vào lượt đã đóng.
  const discard = useCallback(() => {
    dirty.current = false
    discards.current++
  }, [])

  return { status, flush, discard }
}
