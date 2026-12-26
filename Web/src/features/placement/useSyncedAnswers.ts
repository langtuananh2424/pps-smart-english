import type { Answers } from '../practice/types'
import { saveDraft } from './api'
import { saveLocal } from './store'
import type { Saved } from './types'
import { useSyncedDraft } from './useSyncedDraft'

export { RETRY_MS } from './useSyncedDraft'

// Câu trả lời phần tự chấm. onClosed: server báo lượt đã hết giờ hoặc đã nộp.
export function useSyncedAnswers(saved: Saved, onClosed: () => void) {
  const { value, setValue, getValue, status, deadlineMs, stop } = useSyncedDraft<Answers>({
    initial: saved.answers,
    deadlineMs: saved.deadlineMs,
    persist: (answers, ms) => saveLocal({ ...saved, answers, deadlineMs: ms }),
    send: (answers) => saveDraft(saved.attemptId, answers, saved.guestToken),
    onClosed,
  })
  return { answers: value, setAnswers: setValue, getAnswers: getValue, status, deadlineMs, stop }
}
