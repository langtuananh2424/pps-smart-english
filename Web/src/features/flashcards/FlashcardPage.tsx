import { useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'
import { Link, Navigate, useLocation, useNavigate, useParams } from 'react-router'
import { ApiError } from '../../lib/api'
import { Skeleton } from '../home/BlockState'
import { useUnitNext } from '../lectures/unitNext'
import { btnNeutral, btnPrimary } from '../lectures/ui'
import { fetchStudy, saveCard, useStudy, type CardAction, type StudyView } from './api'
import { FlashcardFace } from './FlashcardFace'

function Study({ data }: { data: StudyView }) {
  const setId = data.set.id
  const qc = useQueryClient()
  const nav = useNavigate()
  const next = useUnitNext(setId, 'FLASHCARD')
  const listHref = `/bai-giang/khoa/${data.courseId}`
  // Khôi phục: thẻ đã "Nhớ rồi" không vào lượt nữa.
  const [queue, setQueue] = useState(() => data.cards.map((c) => c.id).filter((id) => !data.progress.rememberedCardIds.includes(id)))
  const [flipped, setFlipped] = useState(false)
  const [revealed, setRevealed] = useState(false) // đã lật ít nhất một lần thì mới chọn nhớ/chưa nhớ
  const [completed, setCompleted] = useState(!!data.progress.completedAt)
  const [unsaved, setUnsaved] = useState<Map<number, CardAction>>(new Map())
  const [practice, setPractice] = useState(data.practice)
  const { search } = useLocation() // giữ ?khoa&unit để màn luyện còn nút sang mục kế tiếp
  const cardButton = useRef<HTMLButtonElement>(null)
  const moved = useRef(false)
  const card = data.cards.find((c) => c.id === queue[0])
  const total = data.cards.length
  const done = total - queue.length

  // sang thẻ mới thì trả focus về thẻ để học tiếp bằng bàn phím
  useEffect(() => {
    if (moved.current) cardButton.current?.focus()
  }, [queue])

  const save = async (cardId: number, action: CardAction) => {
    try {
      const p = await saveCard(setId, cardId, action)
      setUnsaved((m) => new Map([...m].filter(([id]) => id !== cardId)))
      if (p.completedAt) {
        // vừa lật hết thẻ: hỏi lại xem bộ này có bài luyện không (lỗi thì thôi, vào lại sẽ thấy)
        if (!completed) fetchStudy(setId).then((v) => setPractice(v.practice), () => {})
        setCompleted(true)
        void qc.invalidateQueries({ queryKey: ['me', 'roadmap'] })
        void qc.invalidateQueries({ queryKey: ['me', 'unit-gate'] })
      }
    } catch {
      setUnsaved((m) => new Map(m).set(cardId, action))
    }
  }

  const flip = () => {
    if (!card) return
    if (!flipped) void save(card.id, { flipped: true })
    setFlipped((f) => !f)
    setRevealed(true)
  }

  const answer = (remembered: boolean) => {
    if (!card) return
    void save(card.id, { flipped: true, remembered })
    moved.current = true
    setFlipped(false)
    setRevealed(false)
    setQueue((q) => (remembered ? q.slice(1) : [...q.slice(1), q[0]]))
  }

  const restart = () => {
    moved.current = true
    setFlipped(false)
    setRevealed(false)
    setQueue(data.cards.map((c) => c.id))
  }

  const practiceLink = practice?.available && (
    <Link to={`/the-tu/${setId}/luyen${search}`} className={`${btnPrimary} rounded-xl text-sm`}>
      {practice.openSession ? 'Luyện tiếp' : 'Luyện từ'}
    </Link>
  )
  const onward = next ?? (
    <Link to={listHref} className={`${btnPrimary} rounded-xl text-sm`}>
      Danh sách bài
    </Link>
  )

  return (
    <div className="mx-auto flex w-full min-w-0 max-w-md flex-col gap-4">
      <div className="flex items-center justify-between gap-3">
        <h1 className="min-w-0 break-words text-xl font-black text-ink">{data.set.title}</h1>
        <button type="button" onClick={() => nav(listHref)} className={`${btnNeutral} shrink-0`}>
          Thoát
        </button>
      </div>
      <div className="flex items-center gap-3">
        <div role="progressbar" aria-label="Tiến độ" aria-valuemin={0} aria-valuemax={total} aria-valuenow={done} className="h-2 flex-1 overflow-hidden rounded-full bg-subtle">
          <div className="h-full rounded-full bg-brand" style={{ width: `${total ? (done / total) * 100 : 0}%` }} />
        </div>
        <span className="text-xs font-black text-brand-strong">
          {done}/{total}
        </span>
      </div>
      {unsaved.size > 0 && (
        <div role="alert" className="flex flex-wrap items-center gap-3 text-sm font-bold text-danger-fg">
          Chưa lưu được.
          <button type="button" onClick={() => unsaved.forEach((a, id) => void save(id, a))} className={btnNeutral}>
            Thử lại
          </button>
        </div>
      )}
      {card ? (
        <>
          <FlashcardFace card={card} flipped={flipped} onFlip={flip} buttonRef={cardButton} />
          {revealed && (
            <div className="grid grid-cols-2 gap-3">
              <button type="button" onClick={() => answer(false)} className={`${btnNeutral} min-h-12`}>
                Chưa nhớ
              </button>
              <button type="button" onClick={() => answer(true)} className={`${btnPrimary} text-sm`}>
                Nhớ rồi
              </button>
            </div>
          )}
          {completed && <div className="flex flex-col gap-2 text-center text-sm font-bold text-success-fg">Đã hoàn thành bộ thẻ{practiceLink}{onward}</div>}
        </>
      ) : (
        <section aria-label="Học xong" className="flex flex-col gap-3 rounded-lg border-2 border-brand bg-page p-5 text-center">
          <h2 className="text-lg font-black text-ink">Bạn đã nhớ hết thẻ</h2>
          <button type="button" onClick={restart} className={btnNeutral}>
            Học lại
          </button>
          {practiceLink}
          {onward}
        </section>
      )}
    </div>
  )
}

function StudyLoader({ setId }: { setId: number }) {
  const q = useStudy(setId)
  if (q.data) return <Study data={q.data} />
  if (q.isPending) return <Skeleton className="mx-auto mt-4 h-64 w-full max-w-md" />
  const error = q.error instanceof ApiError ? q.error : null
  const gate = error?.details as { courseId?: number; topicId?: number } | undefined
  if (error?.code === 'unit_locked' && gate?.courseId) return <Navigate replace to={`/bai-giang/khoa/${gate.courseId}/unit/${gate.topicId}`} />
  return (
    <div role="alert" className="mx-auto mt-6 flex max-w-md flex-col items-center gap-3 text-center font-bold text-ink-secondary">
      {error?.message ?? 'Không tải được bộ thẻ. Kiểm tra kết nối rồi thử lại.'}
      <button type="button" onClick={() => void q.refetch()} className={btnNeutral}>
        Thử lại
      </button>
      <Link to="/bai-giang" className="font-extrabold text-brand-strong underline">
        Về Bài giảng
      </Link>
    </div>
  )
}

// /the-tu/:setId — học thẻ từ (FR-LMS-07).
export function FlashcardPage() {
  const id = Number(useParams().setId)
  if (!Number.isInteger(id) || id <= 0) return <p className="font-bold text-ink-secondary">Không tìm thấy bộ thẻ.</p>
  return <StudyLoader key={id} setId={id} />
}
