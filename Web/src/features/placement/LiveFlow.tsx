import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useState, type ReactNode } from 'react'
import { ApiError } from '../../lib/api'
import { pillNeutral, pillPrimary } from '../practice/questions/ui'
import { fetchAttempt, startWriting } from './api'
import { ExamCode } from './ExamCode'
import { inlineMessage } from './errors'
import { ResultCard } from './ResultCard'
import { SessionPicker } from './SessionPicker'
import { SpeakingPrep } from './SpeakingPrep'
import { panelCard, Shell } from './Shell'
import { loadResultRef, saveResultRef } from './store'
import { slotDay, slotHour } from './time'
import type { Attempt, AttemptRef, Live, WritingStart } from './types'
import { isLostError, WritingSession } from './WritingSession'

interface Props {
  attempt: AttemptRef
  onLeave: () => void // khách: xóa bài khỏi máy; học viên: tạm rời sang trang kiểm tra
  onReenter: () => void // token hết hiệu lực: nhập lại mã
  onContinue?: () => void // còn đề phần tự chấm trên máy
}

const ISSUES = {
  MISSED: 'Bạn đã lỡ giờ vào thi. Hãy chọn ca khác.',
  CANCELLED: 'Ca thi đã bị hủy. Hãy chọn ca khác.',
  ABSENT: 'Bạn đã vắng phần Nói. Hãy chọn ca khác.',
}

const loadingText = (text: string) => <p role="status" className="py-10 text-center font-bold text-ink-secondary">{text}</p>

// Chặng của lượt làm bằng link (đặc tả 15.3): máy chủ tính, ở đây chỉ ánh xạ sang màn.
export function LiveFlow({ attempt, onLeave, onReenter, onContinue }: Props) {
  const { attemptId, guestToken } = attempt
  const [lost, setLost] = useState(false)
  const [writing, setWriting] = useState<WritingStart | null>(null)
  // Mở lại ở tab khác: có thể là người khác trên máy dùng chung nên hỏi trước khi hiện bài đang viết.
  const [sameTab, setSameTab] = useState(() => !guestToken || loadResultRef()?.attemptId === attemptId)
  const own = () => {
    if (guestToken) saveResultRef(attempt)
    setSameTab(true)
  }
  const queryKey = ['placement', 'live', attemptId, guestToken ?? '']
  // Chờ Nói thì làm mới cả khi tab ẩn: khách có thể đang ở tab phòng họp.
  const waitingLive = useQueryClient().getQueryData<Attempt>(queryKey)?.live
  const inBackground = waitingLive?.stage === 'SPEAKING' || waitingLive?.sessionIssue === 'ABSENT'
  const state = useQuery({
    queryKey,
    queryFn: () => fetchAttempt(attemptId, guestToken),
    staleTime: 0,
    gcTime: 0,
    retry: false,
    refetchIntervalInBackground: inBackground, // các chặng khác ngừng khi tab ẩn
    refetchInterval: (q) => {
      const live = q.state.data?.live
      // ABSENT: giáo viên có thể gỡ dấu vắng khi khách tới muộn.
      return live && (['WAITING', 'READY', 'GRADING', 'SPEAKING'].includes(live.stage) || live.sessionIssue === 'ABSENT') && !isLostError(q.state.error) ? live.refreshSec * 1000 : false
    },
  })
  const { refetch, dataUpdatedAt } = state
  const live = state.data?.live

  // Tới giờ mở hoặc hết giờ vào thì đọc lại ngay; khoảng chờ tính theo giờ máy chủ, không theo đồng hồ máy.
  useEffect(() => {
    const until = live?.stage === 'WAITING' ? live.session?.startsAt : live?.stage === 'READY' ? live.session?.entryUntil : null
    if (!until || !live) return
    const ms = Math.max(1000, Date.parse(until) - Date.parse(live.serverNow) + 500)
    const t = setTimeout(() => void refetch(), Math.min(ms, 2 ** 31 - 1))
    return () => clearTimeout(t)
  }, [live, dataUpdatedAt, refetch])

  const gone = lost || isLostError(state.error)
  const leave = (
    <button type="button" onClick={onLeave} className={`${pillNeutral} self-center`}>{guestToken && live?.stage !== 'DONE' ? 'Không phải bài của tôi' : 'Làm bài khác'}</button>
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
    ) : loadingText('Đang tải…'))
  }

  const { result } = state.data
  // Lượt không có phần Viết (live vắng): chỉ còn kết quả.
  const stage = live?.stage ?? (result ? 'DONE' : 'AUTO')

  if (stage === 'WRITING' && !sameTab) {
    return frame(
      <section className={panelCard}>
        <h1 className="text-2xl font-black text-ink">Bài Viết đang làm dở</h1>
        <p className="font-semibold text-ink-secondary">Đồng hồ vẫn đang chạy.</p>
        <button type="button" onClick={own} className={pillPrimary}>Viết tiếp</button>
        {leave}
      </section>,
    )
  }
  if (stage === 'WRITING' || (stage === 'READY' && writing)) {
    return (
      <WritingGate
        attempt={attempt}
        data={writing}
        onData={setWriting}
        onDone={() => void refetch().then(() => setWriting(null))}
        onLost={() => setLost(true)}
      />
    )
  }
  if (stage === 'AUTO') {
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

  const retake = !!live?.retake || live?.sessionIssue === 'ABSENT'
  const written = retake || stage === 'SPEAKING' || stage === 'GRADING'
  const hasSpeaking = !!(live?.speaking || result?.pendingSkills?.includes('SPEAKING') || result?.manualSkills?.SPEAKING)
  const skills = !hasSpeaking ? 'Viết' : written ? 'Nói' : 'Viết, Nói'
  const score = result && <ResultCard result={result} guest={!!guestToken} writingSent={written} />
  return frame(
    <>
      {state.isError && <p role="status" className="text-center text-sm font-bold text-ink-secondary">Mất kết nối, đang thử lại.</p>}
      {stage === 'CHOOSE_SESSION' && live?.sessionIssue && (
        <p role="alert" className="mx-auto w-full max-w-2xl rounded-md bg-danger-bg px-4 py-3 text-sm font-bold text-danger">
          {ISSUES[live.sessionIssue]}
        </p>
      )}
      {(stage === 'WAITING' || stage === 'READY') && live?.session && <Slot attempt={attempt} live={live} hasSpeaking={hasSpeaking} onData={(w) => { own(); setWriting(w) }} onChanged={() => void refetch()} />}
      {stage === 'SPEAKING' && <SpeakingPrep attempt={attempt} speaking={live?.speaking} />}
      {/* Chờ Nói: band đã có đứng ngay dưới đề. */}
      {stage === 'SPEAKING' && score}
      {stage !== 'DONE' && live?.code && <ExamCode code={live.code} purpose={skills} />}
      {stage === 'CHOOSE_SESSION' && <SessionPicker attempt={attempt} skills={hasSpeaking ? skills : 'Viết'} onChanged={() => void refetch()} />}
      {stage !== 'SPEAKING' && score}
      {leave}
    </>,
  )
}

interface SlotProps {
  attempt: AttemptRef
  live: Live
  hasSpeaking: boolean
  onData: (w: WritingStart) => void
  onChanged: () => void
}

// Màn chờ (WAITING) và tới giờ (READY).
function Slot({ attempt, live, hasSpeaking, onData, onChanged }: SlotProps) {
  const [change, setChange] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const session = live.session!
  const ready = live.stage === 'READY'
  const retake = !!live.retake // thi lại Nói: không có giờ vào và nút bắt đầu, chờ giáo viên mời
  const skills = retake ? 'Nói' : hasSpeaking ? 'Viết, Nói' : 'Viết'
  const start = async () => {
    setBusy(true)
    setError(null)
    try {
      onData(await startWriting(attempt.attemptId, attempt.guestToken))
    } catch (e) {
      setError(e instanceof ApiError && e.code === 'placement_writing_closed' ? 'Chưa tới giờ hoặc đã hết giờ vào thi.' : inlineMessage(e))
      onChanged()
    } finally {
      setBusy(false)
    }
  }
  return (
    <>
      <section className={`${panelCard} w-full`}>
        <h1 className="text-2xl font-black text-ink" aria-live="polite">{ready ? 'Đã tới giờ thi Viết' : `Chờ tới ca thi ${retake ? 'Nói' : 'Viết'}`}</h1>
        <p className="font-black text-ink first-letter:uppercase">{slotDay(session.startsAt)}</p>
        <p className="font-semibold text-ink-secondary">
          {retake
            ? `${slotHour(session.startsAt)} · giáo viên sẽ mời bạn vào phòng`
            : `${slotHour(session.startsAt)}, vào thi đến ${slotHour(session.entryUntil)} · làm Viết trong ${Math.round(live.writingTimeLimitSec / 60)} phút`}
        </p>
        {error && <p role="alert" className="text-sm font-bold text-danger">{error}</p>}
        {ready ? (
          <button type="button" onClick={() => void start()} disabled={busy} className={pillPrimary}>{busy ? 'Đang mở đề…' : 'Bắt đầu Viết'}</button>
        ) : (
          <button type="button" aria-expanded={change} onClick={() => setChange((v) => !v)} className={pillNeutral}>Đổi ca</button>
        )}
      </section>
      {!ready && change && <SessionPicker attempt={attempt} skills={skills} currentId={session.id} onChanged={() => { setChange(false); onChanged() }} />}
    </>
  )
}

interface GateProps {
  attempt: AttemptRef
  data: WritingStart | null
  onData: (w: WritingStart) => void
  onDone: () => void
  onLost: () => void
}

// Tải lại trang giữa lúc viết: gọi lại "bắt đầu" để lấy đề và nháp, giờ không đổi.
function WritingGate({ attempt, data, onData, onDone, onLost }: GateProps) {
  const [error, setError] = useState<unknown>(null)
  const [tries, setTries] = useState(0)
  useEffect(() => {
    if (data) return
    let alive = true
    setError(null)
    startWriting(attempt.attemptId, attempt.guestToken).then(
      (w) => alive && onData(w),
      (e) => {
        if (!alive) return
        if (isLostError(e)) return onLost()
        setError(e)
        if (e instanceof ApiError && e.status === 409) onDone()
      },
    )
    return () => { alive = false }
    // eslint-disable-next-line react-hooks/exhaustive-deps -- chỉ gọi lại khi chưa có đề hoặc bấm thử lại
  }, [data, tries, attempt.attemptId, attempt.guestToken])

  if (data && data.questions.length === 0) {
    return (
      <Shell>
        <section role="alert" className={panelCard}>
          <h1 className="text-2xl font-black text-ink">Đề Viết chưa sẵn sàng</h1>
          <p className="font-semibold text-ink-secondary">Hãy liên hệ trung tâm. Bài đã viết vẫn được giữ.</p>
          <button type="button" onClick={() => startWriting(attempt.attemptId, attempt.guestToken).then(onData, () => {})} className={pillPrimary}>Thử lại</button>
        </section>
      </Shell>
    )
  }
  if (data) return <WritingSession attempt={attempt} start={data} onDone={onDone} onLost={onLost} />
  return (
    <Shell>
      {error ? (
        <section role="alert" className={panelCard}>
          <h1 className="text-2xl font-black text-ink">Chưa mở được đề Viết</h1>
          <p className="font-semibold text-ink-secondary">{inlineMessage(error)} Bài đã viết vẫn lưu trên máy.</p>
          <button type="button" onClick={() => setTries((n) => n + 1)} className={pillPrimary}>Thử lại</button>
        </section>
      ) : loadingText('Đang mở đề Viết…')}
    </Shell>
  )
}
