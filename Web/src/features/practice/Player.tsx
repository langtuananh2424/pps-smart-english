import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react'
import { ApiError } from '../../lib/api'
import { pillPrimary } from './questions/ui'
import { isAiType, isReflexClip, isReflexSet, isReflexType, labelOf } from '../exercises/format'
import { ReflexSession } from './reflex/ReflexSession'
import { ReflexSetSession } from './speakingReflex/ReflexSetSession'
import { ReflexClipSession } from './reflexClip/ReflexClipSession'
import { AiAnswer } from './ai/AiAnswer'
import { isSent, writingKey, type SendAction } from './ai/answer'
import { useAiRefs } from './ai/useAiRefs'
import { rememberStatsBefore, STATS_KEY } from '../gamification/api'
import type { MeStats } from '../home/types'
import { fetchProgress, fromItems, pauseAttempt, resumeAttempt, submitOrFetch } from './api'
import { BottomBar } from './BottomBar'
import { CheckBar, RevealedAnswer } from './CheckBar'
import { CamHint, CamNoticeContext } from './CamHint'
import type { CamMood } from '../gamification/cam/CamMascot'
import { ConfirmDialog } from './ConfirmDialog'
import { GroupPassage } from './GroupPassage'
import { GroupVideo } from './GroupVideo'
import { VideoQuizGroup } from './video/VideoQuizGroup'
import { isVideoQuizQuestion } from './video/quizQuestions'
import { GroupAudio } from './listening/GroupAudio'
import { useQuizKeys } from './useQuizKeys'
import { LeaveGuard } from './LeaveGuard'
import { PlayHeader, shortTitle } from './PlayHeader'
import { QuestionMediaList, QuestionStem } from './QuestionStem'
import { hasInlineBlank } from './questions/FillText'
import { isSingleTyped } from './questions/GapFill'
import { preloadPracticeMotion, QuestionFeedbackMotion, readyPracticeMotion } from './QuestionFeedback'
import { SfxContext, setSfxAvailable } from './sfx'
import { ErrorCard } from './StatusCard'
import { bookNumbers } from './bookNumber'
import { GroupLayoutView, isHeadLayout, isInlineLayout, LayoutHead, type LayoutItem } from './layout'
import { canCheckAnswer, isAnswerable, isAnswered, rendererOf } from './questions/registry'
import type { Answer, Answers, AttemptResult, Bank, Progress } from './types'
import { clearStoredText } from '../writing/useStoredText'
import { useUiSettings } from '../settings/settingsStore'
import { useCheck, isCheckable, isLocked } from './useCheck'
import { useCountdown } from './useCountdown'
import { useDraft } from './useDraft'

interface Props {
  bank: Bank
  attemptId: number
  onDone: (result: AttemptResult, answers: Answers) => void
  back?: { to: string; label: string; onClick?: () => void }
  embedded?: boolean
  part?: { n: number; total: number; title: string } | null // Luyện ép nộp từng phần (D-224)
  forcedHints?: string[] // gợi ý Cam của bài Đọc, không gắn với câu
}

const SYNC_MS = 60_000

// Nạp tiến độ (nháp + đồng hồ) của lượt rồi mới dựng phiên làm bài.
// Nhóm chỉ có tên (không đoạn văn) mà tên trùng tên bài: hộp tên chỉ lặp lại thanh đầu nên bỏ.
const norm = (t: string) => t.trim().toLocaleLowerCase('vi')
const repeatsTitle = (g: { title?: string | null; passageHtml?: string | null }, bankTitle: string) =>
  !g.passageHtml && !!g.title && norm(g.title) === norm(shortTitle(bankTitle))

export function Player(props: Props) {
  const q = useQuery({
    queryKey: ['attempt', props.attemptId, 'progress'],
    queryFn: () => fetchProgress(props.attemptId),
    refetchInterval: SYNC_MS, // đồng bộ đồng hồ; đổi tab quay lại thì react-query tự refetch
    retry: false,
  })
  if (q.isError && !q.data) return <ErrorCard error={q.error} onRetry={() => q.refetch()} />
  if (!q.data) return <p role="status" className="p-8 text-center font-bold text-ink-secondary">Đang tải…</p>
  return <Session {...props} progress={q.data} syncedAt={q.dataUpdatedAt} />
}

function Session({ bank, attemptId, onDone, back, embedded = false, part, forcedHints = [], progress, syncedAt }: Props & { progress: Progress; syncedAt: number }) {
  const qc = useQueryClient()
  const [answers, setAnswers] = useState<Answers>(() => fromItems(progress.answers))
  const [index, setIndex] = useState(0)
  const article = useRef<HTMLElement>(null)
  const previousIndex = useRef(index)
  const [confirm, setConfirm] = useState(false)
  const [busy, setBusy] = useState(false)
  const [send, setSend] = useState<SendAction | null>(null) // "Gửi chấm" của câu Viết/Nói đang mở
  const [error, setError] = useState<string | null>(null)
  const [autoSubmitted, setAutoSubmitted] = useState(false) // bộ phản xạ tự nộp: session đã hiện lỗi nộp nên bỏ banner trùng
  const [submitError, setSubmitError] = useState<string | null>(null) // riêng lần nộp: bộ phản xạ tự hiện lỗi này, lỗi tạm dừng/kiểm tra không lẫn vào
  const [camError, setCamError] = useState<{ questionId: number; text: string; n: number } | null>(null)
  const [camSlot, setCamSlot] = useState<HTMLDivElement | null>(null)
  const [camCloseKey, setCamCloseKey] = useState(0)
  const [streak, setStreak] = useState(0)
  const [celebrate, setCelebrate] = useState(false)
  const [camMood, setCamMood] = useState<CamMood>('idle')
  const [praise, setPraise] = useState<string | null>(null)
  const [edited, setEdited] = useState<Record<number, boolean>>({})
  const lastReactedCheckId = useRef<number | null>(null)
  const submitting = useRef(false)
  const uploads = useRef(new Set<AbortController>())
  const [uploading, setUploading] = useState(false)
  useEffect(preloadPracticeMotion, [])
  useLayoutEffect(() => {
    const previous = previousIndex.current
    previousIndex.current = index
    const animate = readyPracticeMotion()
    if (previous === index || !article.current || !animate) return
    const distance = index > previous ? 6 : -6
    const playback = animate(article.current, {
      opacity: [0.85, 1],
      transform: [`translateX(${distance}px)`, 'none'],
    }, { duration: 0.18, ease: 'easeOut' })
    return () => playback.cancel()
  }, [index])

  const track = useCallback((ctl: AbortController) => {
    uploads.current.add(ctl)
    setUploading(true)
    return () => { uploads.current.delete(ctl); setUploading(uploads.current.size > 0) }
  }, [])
  useEffect(() => () => uploads.current.forEach((c) => c.abort()), []) // rời Player thì hủy tải lên đang dở
  const ai = useAiRefs(attemptId)
  const question = bank.questions[index]
  const groupOf = (q: typeof question) => bank.groups?.find((g) => g.id === q.groupId)
  const group = groupOf(question)
  // D-220: phần A, B dùng bài đọc, audio, video của bài (Ex.) chứa nó.
  const shared = (group?.partId != null && bank.groups?.find((g) => g.id === group.partId)) || group
  const isVideoQuiz = isVideoQuizQuestion(question, group)
  const paused = progress.paused
  const canPause = bank.mode === 'PRACTICE' && bank.timeLimitSec != null // D-67

  const submit = useCallback(async () => {
    if (submitting.current) return
    submitting.current = true
    setBusy(true)
    setError(null)
    setSubmitError(null)
    try {
      draft.discard()
      // Chụp thống kê trước khi nộp để màn kết quả biết lượt này có mở chuỗi ngày/lên danh hiệu không.
      rememberStatsBefore(attemptId, qc.getQueryData<MeStats>(STATS_KEY))
      const result = await submitOrFetch(attemptId, answersRef.current)
      bank.questions.forEach((x) => clearStoredText(writingKey(attemptId, x.id)))
      onDone(result, answersRef.current)
    } catch (e) {
      submitting.current = false
      setBusy(false)
      // 429/503: lượt vẫn mở, cho nộp lại.
      const msg = e instanceof ApiError && (e.status === 429 || e.status === 503) ? 'Hệ thống đang bận, vui lòng nộp lại sau ít giây.' : e instanceof ApiError ? e.message : 'Không nộp được, kiểm tra kết nối rồi nộp lại.'
      setError(msg)
      setSubmitError(msg)
    }
  }, [attemptId, bank.questions, onDone, qc])
  const answersRef = useRef(answers)
  answersRef.current = answers
  const draft = useDraft(attemptId, answers, !paused, () => void submit())

  const retry = useCheck(attemptId, progress.retry, () => void submit())
  const checkState = retry.checks[question.id]
  const checkable = retry.enabled && isCheckable(question.type) && !isVideoQuiz
  const locked = checkable && isLocked(checkState)
  const feedback = checkable ? checkState : undefined
  const checkEvent = !paused && !busy && retry.lastCheck?.questionId === question.id ? retry.lastCheck : undefined
  const runCheck = async () => {
    setError(null)
    setCamError(null)
    setEdited((e) => (e[question.id] ? { ...e, [question.id]: false } : e))
    const msg = await retry.check(question.id, answers[question.id] ?? {})
    if (msg) setError(msg)
  }

  const secondsLeft = useCountdown(progress.remainingSec, paused, syncedAt, () => void submit())

  const setProgress = (p: Progress) => qc.setQueryData(['attempt', attemptId, 'progress'], p)
  const toggle = async (fn: typeof pauseAttempt) => {
    try {
      setProgress(await fn(attemptId))
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Không thực hiện được, thử lại.')
    }
  }

  // D-147: câu Viết/Nói chỉ tính là đã làm khi đã gửi chấm; bản mở mà chưa gửi (NOT_SUBMITTED, AWAITING_UPLOAD) hay chấm lỗi tính 0 điểm.
  const answered = bank.questions.map((x) => (isAiType(x.type) ? isSent(ai.refs[x.id]) : isAnswered(x.type, answers[x.id])))
  const checked = retry.enabled && (progress.mode ?? bank.mode) === 'PRACTICE'
    ? bank.questions.map((x) => isCheckable(x.type) && !isVideoQuizQuestion(x, groupOf(x)) ? (retry.checks[x.id]?.correct ?? null) : undefined)
    : undefined
  const pending = bank.questions.flatMap((x, i) => (!answered[i] && (isAiType(x.type) || isAnswerable(x.type)) ? [i] : []))
  const zeroAi = pending.filter((i) => isAiType(bank.questions[i].type)).length
  const grading = Object.values(ai.refs).filter((s) => s.status === 'GRADING').length
  const isReflex = isReflexType(question.type, question.variant) // D-158: cả nhóm Video phản xạ là một màn toàn màn hình
  const isClip = isReflexClip(question.type) // D-248: cả Clip phản xạ là một màn ba bước
  const isSet = isReflexSet(question.type) || isClip // D-183: cả bộ phản xạ nói là một màn
  const aiQ = isAiType(question.type) && !isReflex && !isSet
  const last = index === bank.questions.length - 1
  const { Component } = rendererOf(question.type)
  const centerCard = checkable && !group && !question.media?.length && !aiQ && !isReflex && !isSet && !isVideoQuiz
  const twoCol = !!shared?.passageHtml // Figma 10.15: bài đọc bên trái, thẻ câu bên phải từ md
  const { soundEnabled } = useUiSettings()
  const allowSfx = soundEnabled && bank.mode === 'PRACTICE' && !shared?.hasAudio && !isReflex && !isSet && !isVideoQuiz && question.type !== 'SPEAKING'
  useEffect(() => {
    setSfxAvailable(allowSfx) // công tắc âm thanh nằm ở Cài đặt nhanh của AppShell
    return () => setSfxAvailable(false)
  }, [allowSfx])
  // Nút chính của thanh dưới là "Kiểm tra" khi câu tự chấm chưa khóa; nhóm video/phản xạ không có thẻ câu để kiểm tra.
  const needsCheck = checkable && !locked && !isReflex
  const openConfirm = () => {
    ai.refresh() // số câu đang chấm theo trạng thái mới nhất
    setConfirm(true)
  }
  const onChange = (v: Answer | undefined) => {
    setAnswers((a) => ({ ...a, [question.id]: v }))
    setEdited((e) => (e[question.id] ? e : { ...e, [question.id]: true }))
  }
  const go = (n: number) => { retry.clearLastCheck(); setCamError(null); setCamCloseKey((k) => k + 1); setPraise(null); setCamMood('idle'); setIndex(n) }
  // Chọn ô trong bố cục nhóm: thanh số câu nhảy theo, khung câu vẫn là một nên không chạy hiệu ứng chuyển câu
  const focusSlot = (id: number) => {
    const i = bank.questions.findIndex((x) => x.id === id)
    if (i < 0 || i === index) return
    previousIndex.current = i
    go(i)
  }
  useQuizKeys({ article, enabled: !embedded && !paused && !busy && !confirm, index, count: bank.questions.length, onGo: go })
  const setCamNotice = useCallback((text: string | null) => {
    setCamError((prev) => (text ? { questionId: question.id, text, n: (prev?.n ?? 0) + 1 } : null))
  }, [question.id])
  useEffect(() => {
    if (!checkEvent || lastReactedCheckId.current === checkEvent.id) return
    lastReactedCheckId.current = checkEvent.id
    if (checkEvent.correct) {
      setCamCloseKey((k) => k + 1)
      const wrongCount = checkState?.wrongCount ?? 0
      const nextStreak = wrongCount === 0 ? streak + 1 : streak
      setStreak(nextStreak)
      const comeback = wrongCount >= 2
      const milestone = nextStreak >= 3 && nextStreak % 3 === 0
      const big = comeback || milestone || bank.questions.length === 1
      setCelebrate(big)
      setCamMood(big ? 'celebrate' : 'happy')
      const lines = ['Chuẩn rồi!', 'Chính xác!', 'Quá mượt!']
      setPraise(comeback ? 'Vượt qua rồi, đỉnh quá!' : nextStreak >= 2 ? `🔥 ${nextStreak} câu liên tiếp!` : lines[question.id % lines.length])
      const t = setTimeout(() => { setCamMood('idle'); setPraise(null) }, 2000)
      return () => clearTimeout(t)
    }
    setStreak(0)
    setCelebrate(false)
    setCamMood('oops')
    setPraise(null)
    const t = setTimeout(() => setCamMood('idle'), 1600)
    return () => clearTimeout(t)
  }, [bank.questions.length, checkEvent, checkState?.wrongCount, question.id, streak])
  // D-154: bố cục nhóm (phiếu, bảng...) hiện cả nhóm trên một màn, mỗi ô là một câu của bộ.
  const layout = group?.layout
  // D-215: nhóm đặt tên theo sách (Ex. 2) thì ghi số câu của sách, kèm vị trí trong cả bộ để biết còn bao nhiêu câu.
  const nums = bookNumbers(bank.questions, bank.groups ?? [])
  const book = nums.get(question.id)
  const position = book?.label ? `${book.label} · Câu ${book.n} (${index + 1}/${bank.questions.length})` : `Câu ${index + 1}`
  const inline = !aiQ && isInlineLayout(layout) ? layout : null
  const layoutItems: LayoutItem[] = inline
    ? bank.questions.flatMap((x, i) => x.groupId === group!.id && !isVideoQuizQuestion(x, group) ? [{
        question: x, n: nums.get(x.id)?.n ?? i + 1,
        disabled: paused || busy || (retry.enabled && isCheckable(x.type) && (retry.pending || isLocked(retry.checks[x.id]))),
        checkState: retry.enabled ? retry.checks[x.id] : undefined,
        checkEvent: checkEvent?.questionId === x.id ? checkEvent : undefined,
        celebrate,
      }] : [])
    : []
  const stemInAnswer = question.type === 'GAP_FILL' && isSingleTyped(question) && hasInlineBlank(question) // ô trống nằm trong câu: TypedField tự vẽ đề
  const answer = <Component key={question.id} inlinePrompt={stemInAnswer} layout={layout} question={question} value={answers[question.id]} onChange={onChange} checkState={feedback} disabled={paused || busy || locked || (checkable && retry.pending)} />

  return (
    <SfxContext.Provider value={allowSfx}>
    <CamNoticeContext.Provider value={setCamNotice}>
    <div className={embedded ? 'flex flex-1 flex-col justify-between rounded-[20px] border border-line bg-page p-4' : 'flex flex-1 flex-col bg-page'}>
      {!embedded && <LeaveGuard active={() => !submitting.current} clock={secondsLeft != null && !paused} />}
      {!embedded && <PlayHeader title={bank.title} secondsLeft={secondsLeft} draft={draft.status} canPause={canPause} paused={paused} onPause={() => toggle(pauseAttempt)} back={back} camSlot={setCamSlot} />}
      <main className={embedded ? 'relative mx-auto flex w-full flex-1 flex-col' : `relative mx-auto w-full px-4 py-3 ${twoCol ? 'max-w-[1200px]' : 'max-w-[900px]'} ${centerCard ? 'flex w-full flex-1 flex-col' : ''}`}>
        {part && <p className="mb-2 text-[13px] font-extrabold text-brand-strong">Phần {part.n}/{part.total} · {part.title}</p>}
        {error && !confirm && !(isSet && autoSubmitted && submitError) &&<p role="alert" className="mb-3 rounded-md bg-danger-bg px-4 py-2 text-sm font-bold text-danger">{error}</p>}
        <div className={twoCol || aiQ ? 'grid items-start gap-3 md:grid-cols-2' : `flex flex-col gap-3 ${centerCard ? 'md:my-auto' : ''}`}>
          {shared && twoCol && (
            <div className="md:sticky md:top-[88px] md:max-h-[calc(100dvh-180px)] md:overflow-y-auto">
              <GroupPassage group={shared} />
            </div>
          )}
          <div className="flex flex-col gap-3">
            {group && !twoCol && !repeatsTitle(group, bank.title) && <GroupPassage group={group} />}
            {shared && !isVideoQuiz && !isReflex && !isClip && <GroupVideo group={shared} />}
            {isHeadLayout(layout) && <LayoutHead layout={layout} />}
            {shared?.hasAudio && <GroupAudio key={shared.id} attemptId={attemptId} group={shared} mode={bank.playbackMode ?? 'FREE'} defaultLimit={bank.playLimit} disabled={paused || busy} sticky={!embedded} />}
        {isClip ? (
          <ReflexClipSession
            key="reflex-clip" attemptId={attemptId} group={group ?? null} refs={ai.refs} disabled={paused || busy}
            onSpoken={(id, sub) => ai.set(id, sub, 'SPEAKING', 'GRADING')} track={track}
            onFinished={() => { setAutoSubmitted(true); void submit() }} submitError={autoSubmitted ? submitError : null} // nói xong câu cuối thì tự nộp; submit chặn nộp hai lần
          />
        ) : isSet ? (
          <ReflexSetSession
            key="reflex-set" attemptId={attemptId} questions={bank.questions.filter((x) => isReflexSet(x.type))}
            refs={ai.refs} onSpoken={(id, sub) => ai.set(id, sub, 'SPEAKING', 'GRADING')} track={track}
            onFinished={() => { setAutoSubmitted(true); void submit() }} submitError={submitError} //câu cuối xong thì tự nộp; submit chặn nộp hai lần
          />
        ) : isReflex && group ? (
          <ReflexSession
            key={group.id} attemptId={attemptId} group={group} questions={bank.questions.filter((x) => x.groupId === group.id && isReflexType(x.type, x.variant)).sort((a, b) => (a.payload?.at ?? 0) - (b.payload?.at ?? 0))}
            refs={ai.refs} disabled={paused || busy} onSpoken={(id, sub) => ai.set(id, sub, 'SPEAKING', 'GRADING')} track={track}
          />
        ) : isVideoQuiz && group ? (
          <VideoQuizGroup key={group.id} attemptId={attemptId} group={group} questions={bank.questions.filter((x) => isVideoQuizQuestion(x, group))} answers={answers} onChange={(id, v) => setAnswers((a) => ({ ...a, [id]: v }))} disabled={paused || busy} />
        ) : (
        <article ref={article} aria-label={position} data-check-result={feedback && (locked || !edited[question.id]) ? (feedback.correct ? 'correct' : 'incorrect') : undefined} data-check-locked={locked || undefined} className="group/question flex flex-col gap-3 rounded-lg border-[1.5px] border-line bg-surface p-4 md:p-6">
          {shared !== group && shared?.instruction && <p className="whitespace-pre-line text-sm font-semibold leading-5 text-ink-secondary">{shared.instruction}</p>}
          {group?.instruction && <p className="whitespace-pre-line text-sm font-semibold leading-5 text-ink-secondary">{group.instruction}</p>}
          <p className="text-[13px] font-extrabold leading-[18px] text-brand-strong">
            {book?.label ? position : `Câu ${index + 1}/${bank.questions.length}`} · {question.instruction ?? labelOf(question.type, question.variant)}
          </p>
          {inline ? (
            <GroupLayoutView layout={inline} items={layoutItems} answers={answers} onChange={(id, v) => setAnswers((a) => ({ ...a, [id]: v }))} onFocus={focusSlot} />
          ) : (
            stemInAnswer ? <QuestionMediaList question={question} /> : <QuestionStem question={question} className="text-lg font-black leading-6 text-ink md:text-2xl md:leading-[30px]" />
          )}
          {!aiQ && !inline && (checkable ? (
            <div className="relative">
              {answer}
              <QuestionFeedbackMotion event={checkEvent} celebrate={celebrate} />
            </div>
          ) : answer)}
          {checkable && <CheckBar state={checkState} question={question} layout={layout} showReveal={false} />}
        </article>
        )}
          </div>
          {aiQ && (
            <div className="flex flex-col gap-3">
              <AiAnswer
                key={question.id} question={question} attemptId={attemptId} session={ai.refs[question.id]} loaded={ai.ready} disabled={paused || busy}
                onRef={(id, status) => ai.set(question.id, id, question.type === 'WRITING' ? 'WRITING' : 'SPEAKING', status)} onSend={setSend} track={track}
                onSkip={() => (last ? openConfirm() : go(index + 1))}
              />
            </div>
          )}
        </div>
        {paused && (
          <div className="absolute inset-0 z-10 grid place-items-center rounded-lg bg-page px-4">
            <div className="flex flex-col items-center gap-3 text-center">
              <p className="text-xl font-black text-ink">Đang tạm dừng</p>
              <button type="button" onClick={() => toggle(resumeAttempt)} className={`${pillPrimary} md:!px-8`}>
                Tiếp tục
              </button>
            </div>
          </div>
        )}
      </main>
      <CamHint
        slot={camSlot}
        hints={paused ? [] : [...(question.hints ?? []), ...forcedHints.map((content, i) => ({ id: -1 - i, content }))]}
        notice={
          paused
            ? null
            : camError?.questionId === question.id
              ? camError.text
              : checkable && checkState && !checkState.correct
                ? !locked
                  ? `Chưa đúng, thử lại nhé (còn ${checkState.checksLeft} lượt).`
                  : 'Hết lượt thử lại. Xem đáp án đúng và giải thích bên dưới nhé.'
                : null
        }
        reveal={
          !paused && checkable && checkState && !checkState.correct && locked
            ? <RevealedAnswer state={checkState} question={question} layout={layout} />
            : forcedHints.length > 0 ? <p className="text-sm font-extrabold text-ink">Phần này có chỗ bạn hay nhầm:</p> : undefined
        }
        openKey={
          camError?.questionId === question.id
            ? camError.n + 10_000
            : retry.wrong?.questionId === question.id
              ? retry.wrong.n
              : forcedHints.length > 0 ? 1 : undefined // tự mở một lần ở đầu lượt
        }
        closeKey={camCloseKey}
        mood={camMood}
        praise={paused ? null : praise}
        showMascot={bank.mode === 'PRACTICE' && !isReflex && !isSet && !isVideoQuiz}
        embedded={embedded}
      />
      <BottomBar embedded={embedded} count={bank.questions.length} index={index} answered={answered} checked={checked} onGo={go} onSubmit={openConfirm} disabled={paused || busy} submitDisabled={uploading} submitLabel={part ? 'Nộp phần này' : undefined} send={aiQ ? send : null}
        check={needsCheck ? { onCheck: () => void runCheck(), ready: canCheckAnswer(question, answers[question.id]), disabled: paused || busy || retry.pending || !canCheckAnswer(question, answers[question.id]) } : undefined} />
      {confirm && <ConfirmDialog byPart={!!part} pending={pending} zeroAi={zeroAi} grading={grading} busy={busy} error={error} onGo={(i) => { go(i); setConfirm(false) }} onConfirm={() => void submit()} onCancel={() => setConfirm(false)} />}
    </div>
    </CamNoticeContext.Provider>
    </SfxContext.Provider>
  )
}
