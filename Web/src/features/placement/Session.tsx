import { useCallback, useEffect, useMemo, useRef, useState, type KeyboardEvent as ReactKeyboardEvent, type ReactNode } from 'react'
import { useNavigate } from 'react-router'
import { useOnline } from '../../components/OfflineBanner'
import { SMALL, useMedia } from '../ielts/useMedia'
import { ExamClock } from '../practice/ExamClock'
import { Modal } from '../practice/Modal'
import { pillNeutral, pillPrimary } from '../practice/questions/ui'
import type { Answer } from '../practice/types'
import { useCountdown } from '../practice/useCountdown'
import type { DraftStatus } from '../practice/useDraft'
import { useQuizKeys } from '../practice/useQuizKeys'
import { isNetworkError } from './api'
import { inlineMessage } from './errors'
import { SKILL_TITLE } from './labels'
import { PartBar } from './PartBar'
import { PartView } from './PartView'
import './placement.css'
import { ReviewDialog } from './ReviewDialog'
import { UnansweredDialog } from './UnansweredDialog'
import { buildSkillParts, missingIn } from './sections'
import { SkillIntro } from './SkillIntro'
import type { Saved, Started, Submitted } from './types'
import { usePlacementUi } from './usePlacementUi'
import { useSyncedAnswers, wholeTestIo, type ExamIo } from './useSyncedAnswers'
import { untilOnline } from './useSyncedDraft'

const DRAFT_TEXT: Record<DraftStatus, string> = { idle: '', saving: 'Đang lưu…', saved: 'Đã lưu', failed: 'Lưu thất bại', offline: 'Đang lưu trên máy' }
const TEXT_INPUT = 'input:not([type]), input[type="text"], textarea'

interface Props {
  saved: Saved & { started: Started }
  onDone: (r: Submitted) => void
  io?: ExamIo // vắng: cả đề của đường mặc định
  submitLabel?: string
  top?: ReactNode // thanh tiến trình các phần
}

// Khung làm bài của kiểm tra đầu vào (D-261): không tạm dừng, không gợi ý Cam, mỗi trang một Part.
export function Session({ saved, onDone, io: given, submitLabel = 'Nộp bài', top }: Props) {
  const { started } = saved
  const [io] = useState(() => given ?? wholeTestIo(saved))
  const navigate = useNavigate()
  const [review, setReview] = useState(false)
  const [intro, setIntro] = useState<number | null>(null)
  const [tableCards, setTableCards] = useState(true)
  const [confirmExit, setConfirmExit] = useState(false)
  const [unfinished, setUnfinished] = useState(false) // nghe hết Part mà còn câu trống
  const [busy, setBusy] = useState(false)
  const [waiting, setWaiting] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const current = useRef<HTMLElement | null>(null)
  const submitting = useRef(false)
  const alive = useRef(true)
  useEffect(() => {
    alive.current = true
    return () => { alive.current = false }
  }, [])

  const submitRef = useRef<() => void>(() => { })
  const sync = useSyncedAnswers(saved, () => submitRef.current(), io)
  const { stop, getAnswers } = sync

  const submit = useCallback(async () => {
    if (submitting.current) return
    submitting.current = true
    setBusy(true)
    setError(null)
    stop()
    // Mất mạng: giữ lượt, chờ có mạng rồi gửi lại (câu trả lời đã nằm trên máy).
    while (alive.current) {
      try {
        return onDone(await io.submit(getAnswers()))
      } catch (e) {
        // Lượt đã được nộp (hết giờ tự nộp hoặc tab khác): trang cha lấy kết quả có sẵn.
        if (io.isDone(e)) return onDone({ submitted: true })
        if (io.isLost?.(e)) return io.onLost?.()
        if (!isNetworkError(e)) {
          submitting.current = false
          setBusy(false)
          setError(inlineMessage(e))
          return
        }
        setWaiting(true)
        await untilOnline()
      }
    }
  }, [io, onDone, stop, getAnswers])
  submitRef.current = () => void submit()

  const initialLeft = useMemo(() => Math.max(0, Math.ceil((sync.deadlineMs - Date.now()) / 1000)), [sync.deadlineMs])
  const secondsLeft = useCountdown(initialLeft, false, sync.deadlineMs, () => void submit())

  const parts = useMemo(() => buildSkillParts(started), [started])
  const ordered = useMemo(() => parts.flatMap((p) => p.questions), [parts])
  const { ui, update } = usePlacementUi(io.uiId ?? saved.attemptId)
  const index = Math.max(0, parts.findIndex((p) => p.key === ui.partKey))
  const part = parts[index]
  const [picked, setPicked] = useState<number | null>(null)
  const currentId = part.questions.some((q) => q.id === picked) ? picked! : part.questions[0].id
  const small = useMedia(SMALL)
  const online = useOnline()
  const heading = useRef<HTMLHeadingElement>(null)

  // Cuộn tới câu sau khi Part đã vẽ xong.
  const [jump, setJump] = useState<{ id: number; focus: boolean } | null>(null)
  useEffect(() => {
    const el = jump && (document.getElementById(`pl-q-${jump.id}`) ?? document.getElementById(`ielts-q-${jump.id}`))
    if (!el) return
    el.scrollIntoView?.({ block: 'center' })
    if (jump.focus) el.querySelector<HTMLElement>(TEXT_INPUT)?.focus({ preventScroll: true })
  }, [jump])
  // Phím tắt và đánh dấu số áp dụng cho câu đang làm (ô trong bố cục do thành phần chung vẽ nên đánh dấu qua DOM).
  useEffect(() => {
    const el = document.getElementById(`pl-q-${currentId}`) ?? document.getElementById(`ielts-q-${currentId}`)
    current.current = el
    el?.setAttribute('data-current', 'true')
    return () => el?.removeAttribute('data-current')
  })

  const go = (i: number, questionId?: number, focus = false) => {
    const target = parts[i]
    update((u) => ({ partKey: target.key, introSeen: target.skill === part.skill ? u.introSeen : [...new Set([...u.introSeen, part.skill, target.skill])] }))
    setIntro(null)
    setReview(false)
    setUnfinished(false)
    setPicked(questionId ?? target.questions[0].id)
    setJump(questionId == null ? null : { id: questionId, focus })
    if (questionId == null) heading.current?.focus({ preventScroll: true }) // Part cũ bị gỡ: đưa focus về tên Part mới
  }
  // Sang kỹ năng mới lần đầu thì giới thiệu trước.
  const move = (i: number, questionId?: number) => {
    const skill = parts[i].skill
    if (skill !== part.skill && !ui.introSeen.includes(skill)) return setIntro(i)
    go(i, questionId)
  }
  const partOf = (questionId: number) => parts.findIndex((p) => p.questions.some((q) => q.id === questionId))
  const open = (questionId: number) => go(partOf(questionId), questionId, true)

  useQuizKeys({
    article: current,
    enabled: !busy && !review && !unfinished && intro == null && !confirmExit,
    index: ordered.findIndex((q) => q.id === currentId),
    count: ordered.length,
    onGo: (n) => {
      const id = ordered[n].id
      const i = partOf(id)
      if (i === index) {
        setPicked(id)
        setJump({ id, focus: false })
      } else move(i, id)
    },
  })

  // Enter trong ô điền sang ô kế của Part; ô cuối thì tới nút sang Part.
  const onEnter = (e: ReactKeyboardEvent<HTMLElement>) => {
    const t = e.target as HTMLElement
    if (e.key !== 'Enter' || e.nativeEvent.isComposing || !(t instanceof HTMLInputElement) || !t.matches(TEXT_INPUT)) return
    e.preventDefault()
    const inputs = [...e.currentTarget.querySelectorAll<HTMLElement>(TEXT_INPUT)]
    const next = inputs[inputs.indexOf(t) + 1] ?? document.querySelector<HTMLElement>('[data-next-part]') // nằm ở thanh dưới
    next?.focus()
  }

  const onChange = (id: number, v: Answer | undefined) => sync.setAnswers({ ...sync.getAnswers(), [id]: v })
  const following = parts[index + 1]
  const next = () => (following ? move(index + 1) : setReview(true))
  // Ca thi: audio của Part phát hết thì tự sang Part sau như thi thật; còn câu trống thì hỏi trước (D-265).
  const onListened = () => {
    if (busy || review || confirmExit || intro != null) return
    if (following && missingIn(part, sync.getAnswers()).length) setUnfinished(true)
    else next()
  }
  const range = part.questions.length === 1 ? `Câu ${part.first + 1}` : `Câu ${part.first + 1}–${part.first + part.questions.length}`
  const introPart = intro == null ? null : parts[intro]

  return (
    // Mất mạng: chừa chỗ cho thông báo chung ở mép trên để không che đồng hồ và nút Nộp bài.
    <div data-skill={part.skill} className={`pps-place flex h-dvh flex-col overflow-hidden ${online ? '' : 'pt-16 md:pt-12'}`}>
      <h2 className="sr-only">{started.title}</h2>
      {top}
      <header className="flex shrink-0 items-center gap-2 px-3 py-2 md:gap-3 md:px-5">
        <button type="button" aria-label="Rời bài kiểm tra, bài làm được giữ trên máy" onClick={() => setConfirmExit(true)} className="size-11 shrink-0 rounded-[14px] bg-surface font-black text-ink">✕</button>
        <div className="flex min-w-0 flex-1 flex-col leading-tight md:flex-row md:flex-wrap md:items-baseline md:gap-x-3">
          <h1 ref={heading} tabIndex={-1} className="whitespace-nowrap outline-none text-[19px] font-black text-[var(--c)] md:text-[28px]">{SKILL_TITLE[part.skill] ?? part.skill} Part {part.no}</h1>
          <p className="text-sm font-extrabold text-ink md:text-base">{range}</p>
        </div>
        <span role="status" className={`text-xs font-extrabold ${sync.status === 'failed' ? 'text-danger' : 'text-ink-secondary'} ${sync.status === 'failed' ? '' : 'max-md:sr-only'}`}>
          {DRAFT_TEXT[sync.status]}
        </span>
        {secondsLeft != null && <ExamClock secondsLeft={secondsLeft} className={secondsLeft > 300 ? '!bg-transparent !px-1 !text-base !text-ink' : ''} />}
        <button type="button" onClick={() => setReview(true)} disabled={busy} className={`${pillPrimary} !px-3 max-md:!text-sm md:!px-5`}>{submitLabel}</button>
      </header>
      {(sync.status === 'offline' || waiting) && (
        <p role="status" className="mx-3 mb-2 shrink-0 rounded-md bg-surface px-4 py-2 text-sm font-bold text-ink md:mx-5">
          {waiting ? 'Mất mạng: bài sẽ được nộp ngay khi có mạng. Bạn không cần làm lại.' : 'Đang lưu trên máy, sẽ gửi khi có mạng. Bạn vẫn làm bài tiếp được.'}
        </p>
      )}
      {error && !review && <p role="alert" className="mx-3 mb-2 shrink-0 rounded-md bg-danger-bg px-4 py-2 text-sm font-bold text-danger md:mx-5">{error}</p>}
      <main key={part.key} onKeyDown={onEnter} className="flex min-h-0 flex-1 flex-col">
        <PartView
          attemptId={saved.attemptId}
          listen={saved.started.listenLimit != null ? saved : undefined}
          onListened={onListened}
          part={part}
          answers={sync.answers}
          flags={ui.flags}
          marks={part.group ? ui.marks[part.group.id] : undefined}
          onMarks={(id, m) => update((u) => ({ marks: { ...u.marks, [id]: m } }))}
          disabled={busy}
          tableView={small && tableCards ? 'cards' : 'table'}
          onToggleView={small ? () => setTableCards((v) => !v) : undefined}
          onChange={onChange}
          onFocus={setPicked}
        />
      </main>
      <PartBar
        parts={parts}
        index={index}
        currentId={currentId}
        answers={sync.answers}
        flags={ui.flags}
        disabled={busy}
        onPart={move}
        onQuestion={open}
        nextLabel={following ? `Sang ${SKILL_TITLE[following.skill] ?? following.skill} Part ${following.no}` : 'Xem lại và nộp'}
        onNext={next}
        onFlag={() => update((u) => ({ flags: u.flags.includes(currentId) ? u.flags.filter((x) => x !== currentId) : [...u.flags, currentId] }))}
      />
      {unfinished && following && !busy && (
        <UnansweredDialog part={part} missing={missingIn(part, sync.answers)} nextLabel={`Sang Part ${following.no}`} onGo={open} onNext={() => { setUnfinished(false); next() }} onClose={() => setUnfinished(false)} />
      )}
      {review && (
        <ReviewDialog submitLabel={submitLabel} note={given ? 'Nộp rồi không quay lại phần này.' : undefined} parts={parts} answers={sync.answers} flags={ui.flags} busy={busy} waiting={waiting} error={error} onGo={open} onSubmit={() => void submit()} onClose={() => setReview(false)} />
      )}
      {introPart && !busy && (
        <SkillIntro
          skill={introPart.skill}
          from={part.skill}
          parts={parts.filter((p) => p.skill === introPart.skill).length}
          questions={parts.filter((p) => p.skill === introPart.skill).reduce((n, p) => n + p.questions.length, 0)}
          onStart={() => go(intro!)}
          onClose={() => setIntro(null)}
        />
      )}
      {confirmExit && (
        <Modal title="Rời bài kiểm tra?" onClose={() => setConfirmExit(false)}>
          <p className="mt-2 text-sm font-semibold text-ink-secondary">Bài làm đã được lưu trên máy, nhưng đồng hồ vẫn tiếp tục chạy và không thể tạm dừng.</p>
          <div className="mt-5 flex justify-end gap-3">
            <button type="button" onClick={() => setConfirmExit(false)} className={`${pillPrimary} !h-11 !text-base`}>Làm tiếp</button>
            <button type="button" onClick={() => navigate('/khoa-hoc')} className={`${pillNeutral} !h-11 !text-base`}>Rời khỏi bài</button>
          </div>
        </Modal>
      )}
    </div>
  )
}
