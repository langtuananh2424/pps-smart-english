import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useState, type ReactNode } from 'react'
import { formatBand } from '../courses/format'
import { pillNeutral, pillPrimary } from '../practice/questions/ui'
import { formatScore } from '../practice/ResultView'
import { fetchAttempt, startStep } from './api'
import { ExamCode } from './ExamCode'
import { inlineMessage, isLostError } from './errors'
import { timeLabel } from './Intro'
import { levelLabel, SKILL_LABEL } from './labels'
import { ResultCard } from './ResultCard'
import { SpeakingQuestions } from './SpeakingPrep'
import { unlockPlayer } from './sessionPlayer'
import { RoomLink, SpeakingStep } from './SpeakingStep'
import { panelCard, Shell } from './Shell'
import { StepBar } from './StepBar'
import { StepExam } from './StepExam'
import { clearStepDraft, loadResultRef, saveResultRef } from './store'
import type { Attempt, AttemptRef, PlacementResult, StepPaper } from './types'

interface Props {
  attempt: AttemptRef
  onLeave: () => void // khách: xóa bài khỏi máy; học viên: tạm rời sang trang kiểm tra
  onReenter: () => void // token hết hiệu lực: nhập lại mã
  onContinue?: () => void // còn đề trên máy (lượt kiểu cũ, không chia phần)
}

const label = (skill: string) => SKILL_LABEL[skill] ?? skill

// Chặng của lượt làm bằng link (đặc tả 17.6): máy chủ tính, ở đây chỉ ánh xạ sang màn.
export function LiveFlow({ attempt, onLeave, onReenter, onContinue }: Props) {
  const { attemptId, guestToken } = attempt
  const [lost, setLost] = useState(false)
  const [paper, setPaper] = useState<StepPaper | null>(null)
  // Mở lại ở tab khác: có thể là người khác trên máy dùng chung nên hỏi trước khi hiện bài.
  const [sameTab, setSameTab] = useState(() => !guestToken || loadResultRef()?.attemptId === attemptId)
  const own = () => {
    if (guestToken) saveResultRef(attempt)
    setSameTab(true)
  }
  const qc = useQueryClient()
  const queryKey = ['placement', 'live', attemptId, guestToken ?? '']
  // Thi Nói thì làm mới cả khi tab ẩn: khách đang ở tab phòng họp.
  const inBackground = qc.getQueryData<Attempt>(queryKey)?.live?.stage === 'SPEAKING'
  const state = useQuery({
    queryKey,
    queryFn: () => fetchAttempt(attemptId, guestToken),
    staleTime: 0,
    gcTime: 0,
    retry: false,
    refetchIntervalInBackground: inBackground, // các chặng khác ngừng khi tab ẩn
    refetchInterval: (q) => {
      const live = q.state.data?.live
      return live && (live.stage === 'SPEAKING' || live.stage === 'GRADING') && !isLostError(q.state.error) ? live.refreshSec * 1000 : false
    },
  })
  const { refetch } = state
  const live = state.data?.live
  const result = state.data?.result
  // Lượt kiểu cũ không chia phần (live vắng): chỉ còn kết quả, hoặc làm tiếp đề trên máy.
  const stage = live?.stage ?? (result ? 'DONE' : 'AUTO')
  const current = live?.steps.find((s) => s.status === 'CURRENT')
  const open = current && paper?.skill === current.skill && (stage === 'READY' || stage === 'RUNNING') ? paper : null
  const running = stage === 'RUNNING' || (stage === 'READY' && !!open)

  const apply = (next?: Attempt) => {
    if (!next) return void refetch()
    void qc.cancelQueries({ queryKey }).then(() => qc.setQueryData(queryKey, next))
  }
  // Phần đã xong thì bỏ nháp trên máy (kể cả khi máy chủ tự nộp).
  useEffect(() => {
    for (const s of live?.steps ?? []) if (s.status === 'DONE') clearStepDraft(attemptId, s.skill)
  }, [live, attemptId])

  const gone = lost || isLostError(state.error)
  const asking = !sameTab && (stage === 'RUNNING' || stage === 'SPEAKING')
  // Đổi màn thì đưa focus về tiêu đề màn mới.
  const screen = gone ? 'gone' : state.data ? `${stage}:${current?.skill ?? ''}:${open ? 'paper' : ''}:${asking}` : ''
  useEffect(() => {
    if (!screen) return
    const title = document.querySelector<HTMLElement>('h1')
    if (!title) return
    title.tabIndex = -1
    title.style.outline = 'none' // không phải nút, chỉ để trình đọc màn hình bắt đầu từ đây
    title.focus()
  }, [screen])

  const leave = (
    <button type="button" onClick={onLeave} className={`${pillNeutral} self-center`}>{guestToken && stage !== 'DONE' ? 'Không phải bài của tôi' : 'Làm bài khác'}</button>
  )
  const frame = (children: ReactNode) => <Shell><div className="flex flex-col gap-4">{children}</div></Shell>

  if (gone) {
    return frame(
      <section role="alert" className={panelCard}>
        <h1 className="text-2xl font-black text-ink">{guestToken ? 'Bài đã mở trên máy khác' : 'Không mở được bài này'}</h1>
        <p className="font-semibold text-ink-secondary">{guestToken ? 'Nhập lại mã dự thi để làm tiếp trên máy này.' : 'Lượt làm bài không còn hiệu lực.'}</p>
        {guestToken && <button type="button" onClick={onReenter} className={pillPrimary}>Nhập lại mã</button>}
        <button type="button" onClick={onLeave} className={pillNeutral}>Về trang kiểm tra</button>
      </section>,
    )
  }
  if (!state.data) {
    return frame(state.isError ? (
      <section role="alert" className={panelCard}>
        <h1 className="text-2xl font-black text-ink">Chưa mở được bài</h1>
        <p className="font-semibold text-ink-secondary">{inlineMessage(state.error)}</p>
        <button type="button" onClick={() => void refetch()} className={pillPrimary}>Thử lại</button>
        {leave}
      </section>
    ) : <p role="status" className="py-10 text-center font-bold text-ink-secondary">Đang tải…</p>)
  }
  if (stage === 'AUTO' || !live) {
    if (result) return frame(<><ResultCard result={result} guest={!!guestToken} />{leave}</>)
    return frame(
      <section className={panelCard}>
        <h1 className="text-2xl font-black text-ink">Bài đang làm dở</h1>
        {onContinue
          ? <button type="button" onClick={onContinue} className={pillPrimary}>Tiếp tục bài đang làm</button>
          : <p className="font-semibold text-ink-secondary">Làm tiếp trên máy đã bắt đầu, hoặc mở lại link làm bài.</p>}
        <button type="button" onClick={() => void refetch()} className={pillNeutral}>Làm mới</button>
        {leave}
      </section>,
    )
  }
  if (asking) {
    return frame(
      <>
        <section className={panelCard}>
          <h1 className="text-2xl font-black text-ink">{current ? `Phần ${label(current.skill)} đang làm dở` : 'Bài đang làm dở'}</h1>
          {stage === 'RUNNING' && <p className="font-semibold text-ink-secondary">Đồng hồ vẫn đang chạy.</p>}
          <button type="button" onClick={own} className={pillPrimary}>Làm tiếp</button>
          {leave}
        </section>
      </>,
    )
  }
  const bar = <StepBar steps={live.steps} />
  if (running && current) {
    return <StepExam key={current.skill} attempt={attempt} skill={current.skill} paper={open} onPaper={setPaper} onDone={apply} onLost={() => setLost(true)} top={bar} />
  }

  const index = live.steps.findIndex((s) => s.status === 'CURRENT')
  const submitted = index > 0 ? live.steps[index - 1].skill : undefined // phần vừa xong, kể cả sau khi tải lại trang
  const last = live.steps.every((s) => s.status === 'DONE' || s.status === 'CURRENT')
  return frame(
    <>
      {state.isError && <p role="status" className="text-center text-sm font-bold text-ink-secondary">Mất kết nối, đang thử lại.</p>}
      {stage !== 'DONE' && bar}
      {submitted && <Submitted skill={submitted} result={result} />}
      {stage === 'READY' && current && <ReadyCard attempt={attempt} skill={current.skill} timeLimitSec={current.timeLimitSec} listenLimit={current.skill === 'LISTENING' ? live.listenLimit : null} onPaper={(p) => { own(); setPaper(p) }} onStale={() => void refetch()} onLost={() => setLost(true)} />}
      {stage === 'SPEAKING' && (
        <SpeakingStep attempt={attempt} roomUrl={live.speaking?.roomUrl ?? null} canDefer={live.canDefer} last={last} onState={apply} onStale={() => void refetch()} onLost={() => setLost(true)} />
      )}
      {stage === 'GRADING' && (
        <section className={`${panelCard} w-full`}>
          <h1 className="text-2xl font-black text-ink">Đã làm xong các phần</h1>
          {!result && <p className="font-semibold text-ink-secondary">Giáo viên đang chấm bài.</p>}
          {live.speaking && <RoomLink url={live.speaking.roomUrl} />}
        </section>
      )}
      {stage !== 'DONE' && <ExamCode code={live.code} />}
      {stage === 'SPEAKING' && <SpeakingQuestions attempt={attempt} />}
      {stage === 'GRADING' && live.speaking && <SpeakingAgain attempt={attempt} />}
      {result && (stage === 'GRADING' || stage === 'DONE') && <ResultCard result={result} guest={!!guestToken} writingSent />}
      {leave}
    </>,
  )
}

// Band hoặc trình độ của phần vừa nộp, hiện ngay; phần giáo viên chấm chỉ báo đã nộp.
function Submitted({ skill, result }: { skill: string; result?: PlacementResult }) {
  const score = result?.skills[skill]
  if (skill === 'SPEAKING') return null
  return (
    <p role="status" className="mx-auto w-full max-w-lg rounded-md bg-subtle px-4 py-3 text-center text-sm font-bold text-brand-ink">
      Đã nộp {label(skill)}.
      {score && ` ${score.band != null ? `Band ${formatBand(score.band)} · ` : score.level ? `${levelLabel(score.level)} · ` : ''}Đúng ${formatScore(score.correct)}/${score.total} câu`}
    </p>
  )
}

interface ReadyProps {
  attempt: AttemptRef
  skill: string
  timeLimitSec: number | null
  listenLimit?: number | null
  onPaper: (p: StepPaper) => void
  onStale: () => void
  onLost: () => void
}

// Đồng hồ của mỗi phần chỉ chạy khi bấm bắt đầu.
function ReadyCard({ attempt, skill, timeLimitSec, listenLimit, onPaper, onStale, onLost }: ReadyProps) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const start = async () => {
    if (listenLimit != null) unlockPlayer()
    setBusy(true)
    setError(null)
    try {
      onPaper(await startStep(attempt.attemptId, skill, attempt.guestToken))
    } catch (e) {
      if (isLostError(e)) return onLost()
      setError(inlineMessage(e))
      onStale()
    } finally {
      setBusy(false)
    }
  }
  return (
    <section className={`${panelCard} w-full`}>
      <h1 className="text-2xl font-black text-ink">Phần {label(skill)}</h1>
      {timeLimitSec != null && <p className="font-black text-ink">{timeLabel(timeLimitSec)}</p>}
      {listenLimit != null && <p className="font-bold text-ink">{listenLimit > 0 ? `Mỗi đoạn nghe ${listenLimit} lần. ` : ''}Audio tự phát, tạm dừng được, không tua được.</p>}
      <p className="font-semibold text-ink-secondary">Đồng hồ chạy khi bạn bấm bắt đầu.</p>
      {error && <p role="alert" className="text-sm font-bold text-danger">{error}</p>}
      <button type="button" onClick={() => void start()} disabled={busy} className={pillPrimary}>{busy ? 'Đang mở đề…' : 'Bắt đầu'}</button>
    </section>
  )
}

// Bấm nhầm "Đã thi xong" vẫn mở lại được đề Nói khi chưa có band; chỉ tải đề khi mở.
function SpeakingAgain({ attempt }: { attempt: AttemptRef }) {
  const [shown, setShown] = useState(false)
  return (
    <>
      <button type="button" aria-expanded={shown} onClick={() => setShown((v) => !v)} className={`${pillNeutral} self-center`}>{shown ? 'Ẩn đề Nói' : 'Xem lại đề Nói'}</button>
      {shown && <SpeakingQuestions attempt={attempt} />}
    </>
  )
}
