import { useEffect, useState, type ReactNode } from 'react'
import { ApiError } from '../../lib/api'
import { fromItems, toItems } from '../practice/api'
import { pillPrimary } from '../practice/questions/ui'
import type { Answers } from '../practice/types'
import { saveStep, startStep, submitStep } from './api'
import { inlineMessage, isLostError } from './errors'
import { SKILL_LABEL } from './labels'
import { Session } from './Session'
import { panelCard, Shell } from './Shell'
import { clearStepDraft, loadStepDraft, saveStepDraft, stepId } from './store'
import type { Attempt, AttemptRef, Saved, Started, StepPaper } from './types'
import type { ExamIo } from './useSyncedAnswers'
import { isStepClosed } from './useSyncedDraft'
import { WritingSession } from './WritingSession'

interface Props {
  attempt: AttemptRef
  skill: string
  paper: StepPaper | null
  onPaper: (p: StepPaper) => void
  onDone: (state?: Attempt) => void // vắng state: đọc lại trạng thái lượt
  onLost: () => void
  top: ReactNode
}

// Một phần có đồng hồ đang làm. Tải lại trang giữa chừng: gọi lại "bắt đầu" để lấy đề và nháp, giờ không đổi.
export function StepExam({ attempt, skill, paper, onPaper, onDone, onLost, top }: Props) {
  const [error, setError] = useState<unknown>(null)
  const [tries, setTries] = useState(0)
  const name = SKILL_LABEL[skill] ?? skill
  useEffect(() => {
    if (paper) return
    let alive = true
    setError(null)
    startStep(attempt.attemptId, skill, attempt.guestToken).then(
      (p) => alive && onPaper(p),
      (e) => {
        if (!alive) return
        if (isLostError(e)) return onLost()
        setError(e)
        if (isStepClosed(e)) onDone()
      },
    )
    return () => { alive = false }
    // eslint-disable-next-line react-hooks/exhaustive-deps -- chỉ gọi lại khi chưa có đề hoặc bấm thử lại
  }, [paper, tries, skill, attempt.attemptId, attempt.guestToken])

  const unavailable = (paper && paper.questions.length === 0) || (error instanceof ApiError && error.code === 'placement_writing_unavailable')
  const retry = () => {
    if (!paper) return setTries((n) => n + 1)
    void startStep(attempt.attemptId, skill, attempt.guestToken).then(onPaper, () => {})
  }
  if (unavailable || !paper) {
    return (
      <Shell>
        {unavailable || error ? (
          <section role="alert" className={panelCard}>
            <h1 className="text-2xl font-black text-ink">{unavailable ? `Đề ${name} chưa sẵn sàng` : `Chưa mở được phần ${name}`}</h1>
            <p className="font-semibold text-ink-secondary">{unavailable ? 'Hãy liên hệ trung tâm. Bài đã làm vẫn được giữ.' : `${inlineMessage(error)} Bài đã làm vẫn lưu trên máy.`}</p>
            <button type="button" onClick={retry} className={pillPrimary}>Thử lại</button>
          </section>
        ) : <p role="status" className="py-10 text-center font-bold text-ink-secondary">Đang mở phần {name}…</p>}
      </Shell>
    )
  }
  if (skill === 'WRITING') return <WritingSession attempt={attempt} start={paper} onDone={onDone} onLost={onLost} top={top} />
  return <AutoStep attempt={attempt} paper={paper} onDone={onDone} onLost={onLost} top={top} />
}

// Phần tự chấm dùng lại khung làm bài, chỉ có câu của phần này.
function AutoStep({ attempt, paper, onDone, onLost, top }: Pick<Props, 'attempt' | 'onDone' | 'onLost' | 'top'> & { paper: StepPaper }) {
  const [{ saved, io }] = useState(() => {
    const { attemptId, guestToken } = attempt
    const { skill } = paper
    const local = loadStepDraft<Answers>(attemptId, skill)
    const server = fromItems((paper.draft ?? []).flatMap((d) => ('answer' in d ? [d] : [])))
    // Máy còn thay đổi chưa gửi được thì bản máy thắng; không thì theo máy chủ (có thể đã làm tiếp ở máy khác).
    const answers = local?.pending ? { ...server, ...local.value } : { ...local?.value, ...server }
    const title = `Phần ${SKILL_LABEL[skill] ?? skill}`
    const saved: Saved & { started: Started } = {
      attemptId, guestToken, submitted: false, answers, deadlineMs: Date.now() + paper.remainingSec * 1000,
      started: { attemptId, title, startedAt: '', deadlineAt: paper.deadlineAt, timeLimitSec: paper.timeLimitSec, remainingSec: paper.remainingSec, questions: paper.questions, groups: paper.groups, listenLimit: paper.listenLimit },
    }
    const io: ExamIo = {
      persist: (value, _ms, pending) => saveStepDraft(attemptId, skill, value, pending),
      send: (value) => saveStep(attemptId, skill, toItems(value), guestToken),
      submit: async (value) => ({ submitted: true, state: await submitStep(attemptId, skill, toItems(value), guestToken) }),
      isClosed: isStepClosed,
      isDone: isStepClosed,
      isLost: isLostError,
      onLost,
      pending: !!local?.pending,
      uiId: stepId(attemptId, skill),
    }
    return { saved, io }
  })
  return (
    <Session
      saved={saved}
      io={io}
      top={top}
      submitLabel={`Nộp ${SKILL_LABEL[paper.skill] ?? paper.skill}`}
      onDone={(r) => {
        clearStepDraft(attempt.attemptId, paper.skill)
        onDone(r.state)
      }}
    />
  )
}
