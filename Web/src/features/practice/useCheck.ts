import { useRef, useState } from 'react'
import { ApiError } from '../../lib/api'
import { isAiType } from '../exercises/format'
import { checkQuestion, fetchProgress } from './api'
import { isAnswerable } from './questions/registry'
import type { Answer, CheckState, Progress } from './types'

export type LastCheck = { questionId: number; id: number; correct: boolean }

export const CLOSED_CODES = ['attempt_time_up', 'attempt_already_submitted']
const REWRITE = ['CONNECTIVE_REWRITE', 'GRAMMAR_REWRITE'] // chấm bằng AI khi nộp: máy chủ không kiểm tra từng câu

// D-150: dạng tự chấm mới có nút Kiểm tra.
export const isCheckable = (type: string) => isAnswerable(type) && !isAiType(type) && !REWRITE.includes(type)
export const isLocked = (s?: CheckState) => !!s && (s.correct || s.checksLeft <= 0)

// Trạng thái kiểm tra từng câu (FR-EX-04). enabled = lượt áp dụng thử lại (máy chủ trả progress.retry).
export function useCheck(attemptId: number, retry: Progress['retry'], onClosed: () => void) {
  const [checks, setChecks] = useState<Record<number, CheckState>>(() => Object.fromEntries((retry?.checks ?? []).map((c) => [c.questionId, c])))
  const [pending, setPending] = useState(false)
  const [lastCheck, setLastCheck] = useState<LastCheck>()
  const [lastChecks, setLastChecks] = useState<Record<number, LastCheck>>({})
  const checkSequence = useRef(0)
  // D-163: từ lần sai thứ hintAfterWrong (còn lượt) mỗi lần sai tăng n để Cam tự mở lại, kể cả khi sai liên tiếp ở cùng một câu.
  const [wrong, setWrong] = useState<{ questionId: number; n: number } | null>(null)

  const handleError = async (questionId: number, e: unknown): Promise<string> => {
    const code = e instanceof ApiError ? e.code : undefined
    if (code === 'retry_exhausted') {
      // Lấy lại trạng thái từ máy chủ để câu khóa sai có đáp án và giải thích; lỗi thì chỉ khóa.
      const fresh = await fetchProgress(attemptId).then((p) => p.retry?.checks.find((c) => c.questionId === questionId)).catch(() => undefined)
      setChecks((c) => ({ ...c, [questionId]: fresh ?? { questionId, correct: false, checksLeft: 0, wrongCount: c[questionId]?.wrongCount ?? 0 } }))
    }
    if (code && CLOSED_CODES.includes(code)) onClosed()
    return e instanceof ApiError ? e.message : 'Không kiểm tra được, kiểm tra kết nối rồi thử lại.'
  }

  // Trả thông báo lỗi (nếu có) để màn làm bài hiện.
  const check = async (questionId: number, answer: Answer): Promise<string | null> => {
    setPending(true)
    try {
      const r = await checkQuestion(attemptId, questionId, answer)
      const evt: LastCheck = { questionId, id: ++checkSequence.current, correct: r.correct }
      setChecks((c) => ({ ...c, [questionId]: r }))
      setLastCheck(evt)
      setLastChecks({ [questionId]: evt })
      if (!r.correct && (r.checksLeft <= 0 || r.wrongCount >= (retry?.hintAfterWrong ?? 2))) setWrong((w) => ({ questionId, n: (w?.n ?? 0) + 1 }))
      return null
    } catch (e) {
      return await handleError(questionId, e)
    } finally {
      setPending(false)
    }
  }

  // Kiểm tra đồng thời nhiều câu trong cùng một nhóm bố cục (như bảng, phiếu, ghi chú).
  const checkMany = async (entries: { questionId: number; answer: Answer }[]): Promise<string | null> => {
    if (!entries.length) return null
    setPending(true)
    try {
      const results = await Promise.allSettled(entries.map(({ questionId, answer }) => checkQuestion(attemptId, questionId, answer)))
      const nextChecks: Record<number, CheckState> = {}
      const nextEvents: Record<number, LastCheck> = {}
      let triggerWrong: number | undefined
      let firstError: string | null = null
      for (let i = 0; i < results.length; i++) {
        const res = results[i]
        const qId = entries[i].questionId
        if (res.status === 'fulfilled') {
          const r = res.value
          nextChecks[qId] = r
          nextEvents[qId] = { questionId: qId, id: ++checkSequence.current, correct: r.correct }
          if (!r.correct && (r.checksLeft <= 0 || r.wrongCount >= (retry?.hintAfterWrong ?? 2))) triggerWrong = qId
        } else if (!firstError) {
          firstError = await handleError(qId, res.reason)
        } else {
          void handleError(qId, res.reason)
        }
      }
      if (Object.keys(nextChecks).length) setChecks((c) => ({ ...c, ...nextChecks }))
      if (Object.keys(nextEvents).length) {
        setLastChecks(nextEvents)
        setLastCheck(Object.values(nextEvents)[0])
      }
      if (triggerWrong !== undefined) setWrong((w) => ({ questionId: triggerWrong, n: (w?.n ?? 0) + 1 }))
      return firstError
    } finally {
      setPending(false)
    }
  }

  const clearLastCheck = () => {
    setLastCheck(undefined)
    setLastChecks({})
  }

  return { enabled: retry != null, checks, pending, wrong, check, checkMany, lastCheck, lastChecks, clearLastCheck }
}
