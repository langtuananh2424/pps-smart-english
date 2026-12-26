import type { Answers } from '../practice/types'
import { saveDraft, submitPlacement } from './api'
import { ApiError } from '../../lib/api'
import { saveLocal } from './store'
import type { Saved, Submitted } from './types'
import { isClosedError, useSyncedDraft } from './useSyncedDraft'

export { RETRY_MS } from './useSyncedDraft'

// Chỗ lưu và nơi gửi bài của một lần làm: cả đề (đường mặc định) hoặc một phần của lượt làm bằng link.
export interface ExamIo {
  persist: (answers: Answers, deadlineMs: number, pending: boolean) => void
  send: (answers: Answers) => Promise<{ remainingSec: number }>
  submit: (answers: Answers) => Promise<Submitted>
  isClosed: (e: unknown) => boolean // máy chủ không nhận nháp nữa
  isDone: (e: unknown) => boolean // máy chủ đã nộp rồi: coi như nộp xong
  isLost?: (e: unknown) => boolean // token hết hiệu lực
  onLost?: () => void
  pending?: boolean // bản trên máy chưa gửi được
  uiId?: string
}

export const wholeTestIo = (saved: Saved): ExamIo => ({
  persist: (answers, deadlineMs) => saveLocal({ ...saved, answers, deadlineMs }),
  send: (answers) => saveDraft(saved.attemptId, answers, saved.guestToken),
  submit: (answers) => submitPlacement(saved.attemptId, answers, saved.guestToken),
  isClosed: isClosedError,
  isDone: (e) => e instanceof ApiError && e.code === 'attempt_already_submitted',
})

// Câu trả lời phần tự chấm. onClosed: server báo lượt đã hết giờ hoặc đã nộp.
export function useSyncedAnswers(saved: Saved, onClosed: () => void, io: ExamIo = wholeTestIo(saved)) {
  const { value, setValue, getValue, status, deadlineMs, stop } = useSyncedDraft<Answers>({
    initial: saved.answers,
    deadlineMs: saved.deadlineMs,
    pending: io.pending,
    persist: io.persist,
    send: io.send,
    isClosed: (e) => !!io.isLost?.(e) || io.isClosed(e),
    onClosed: (e) => (io.isLost?.(e) ? io.onLost?.() : onClosed()),
  })
  return { answers: value, setAnswers: setValue, getAnswers: getValue, status, deadlineMs, stop }
}
