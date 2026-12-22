import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState, type ReactNode } from 'react'
import camAvatar from '../../../assets/exercises/cam-kinh-lup.webp'
import { ApiError } from '../../../lib/api'
import { pillNeutral, pillPrimary } from '../questions/ui'
import { clipKey, submitRound, type ClipView } from './api'

interface Props {
  attemptId: number
  view: ClipView
  disabled?: boolean
  onListen?: (questionId: number) => void // phát đoạn video của câu hỏi
}

const Bubble = ({ from, children }: { from: 'cam' | 'me'; children: ReactNode }) =>
  from === 'cam' ? (
    <div className="flex items-end gap-2 self-start">
      <img src={camAvatar} alt="" width={32} height={32} className="shrink-0 rounded-full" />
      <div className="max-w-[85%] rounded-2xl rounded-bl-sm bg-subtle px-3.5 py-2.5 text-base font-semibold text-ink">{children}</div>
    </div>
  ) : (
    <div className="max-w-[85%] self-end rounded-2xl rounded-br-sm bg-brand px-3.5 py-2.5 text-base font-semibold text-white">{children}</div>
  )

// D-248 bước 1: Cam hỏi lần lượt các câu còn mở của vòng bằng chữ, học viên gõ trả lời; trả lời xong câu cuối thì nộp cả vòng,
// Cam chấm một lần và tổng hợp từng câu Đạt/Chưa đạt. Còn câu chưa đạt và còn vòng thì hỏi lại chỉ các câu đó.
export function ClipWriteChat({ attemptId, view, disabled, onListen }: Props) {
  const qc = useQueryClient()
  const open = view.questions.filter((q) => view.openQuestionIds.includes(q.questionId))
  const [texts, setTexts] = useState<Record<number, string>>({})
  const [idx, setIdx] = useState(0)
  const [draft, setDraft] = useState('')
  const [notice, setNotice] = useState<string | null>(null)
  const end = useRef<HTMLDivElement>(null)
  const roundKey = `${view.round}:${view.openQuestionIds.join(',')}`
  useEffect(() => { setTexts({}); setIdx(0); setDraft('') }, [roundKey])
  useEffect(() => { end.current?.scrollIntoView?.({ block: 'end' }) }, [idx, view.pending, view.round])

  const send = useMutation({
    mutationFn: (answers: { questionId: number; text: string }[]) => submitRound(attemptId, answers),
    onSuccess: (v) => { setNotice(null); qc.setQueryData(clipKey(attemptId), v) },
    onError: (e) => setNotice(e instanceof ApiError && e.status === 402 ? 'Bạn đã hết lượt chấm. Nạp thêm lượt rồi gửi lại nhé.' : e instanceof ApiError ? e.message : 'Chưa gửi được, thử lại nhé.'),
  })

  const graded = view.questions.filter((q) => q.passed != null)
  const current = open[idx]
  const allAnswered = !view.pending && open.length > 0 && idx >= open.length
  const answer = () => {
    const t = draft.trim()
    if (!t || !current) return
    setTexts((x) => ({ ...x, [current.questionId]: t }))
    setDraft('')
    setIdx((i) => i + 1)
  }
  const sendRound = () => send.mutate(open.map((q) => ({ questionId: q.questionId, text: texts[q.questionId] ?? '' })))
  useEffect(() => { if (allAnswered && !send.isPending && !send.isError) sendRound() }, [allAnswered]) // eslint-disable-line react-hooks/exhaustive-deps -- nộp một lần khi vừa trả lời xong câu cuối

  return (
    <section aria-label="Bước 1 · Viết" className="flex flex-col gap-3 rounded-lg border-[1.5px] border-line bg-surface p-4 md:p-6">
      <div role="log" aria-label="Trò chuyện với Cam" className="flex max-h-[60vh] flex-col gap-2.5 overflow-y-auto">
        {view.round === 1 && <Bubble from="cam">Mình hỏi bạn các câu trong video nhé. Viết câu trả lời bằng tiếng Anh như khi bạn sẽ nói.</Bubble>}
        {view.round > 1 && graded.length > 0 && (
          <Bubble from="cam">
            <span className="block font-extrabold">Kết quả vòng trước</span>
            <ul className="mt-1 flex flex-col gap-1">
              {graded.map((q) => (
                <li key={q.questionId}>{q.passed ? '✓' : '✗'} {q.prompt}{q.note ? ` · ${q.note}` : ''}</li>
              ))}
            </ul>
            {open.length > 0 && <span className="mt-1 block">Mình hỏi lại {open.length} câu chưa đạt nhé (vòng {view.round}/{view.maxRounds}).</span>}
          </Bubble>
        )}
        {open.slice(0, Math.min(idx + 1, open.length)).map((q) => (
          <div key={q.questionId} className="flex flex-col gap-2.5">
            <Bubble from="cam">
              {q.prompt}
              {q.hint && <span className="mt-1 block text-sm text-ink-secondary">Gợi ý: {q.hint}</span>}
              {onListen && <button type="button" onClick={() => onListen(q.questionId)} className="mt-1 block text-sm font-extrabold text-brand-strong underline">Nghe câu hỏi</button>}
            </Bubble>
            {texts[q.questionId] && <Bubble from="me">{texts[q.questionId]}</Bubble>}
          </div>
        ))}
        {(view.pending || send.isPending) && <Bubble from="cam">Cam đang chấm bài, bạn chờ chút nha…</Bubble>}
        <div ref={end} />
      </div>
      {notice && <p role="alert" className="rounded-md bg-danger-bg p-3 text-sm font-bold text-danger-fg">{notice}</p>}
      {notice && allAnswered && <button type="button" onClick={sendRound} disabled={send.isPending} className={`${pillPrimary} self-start`}>Gửi lại</button>}
      {current && !view.pending && (
        <form className="flex flex-col gap-2" onSubmit={(e) => { e.preventDefault(); answer() }}>
          <textarea
            aria-label="Câu trả lời của bạn" rows={2} maxLength={view.maxAnswerChars} value={draft} disabled={disabled}
            placeholder="Nhập câu trả lời bằng tiếng Anh…" onChange={(e) => setDraft(e.target.value)}
            onKeyDown={(e) => { if (e.key === 'Enter' && !e.shiftKey) { e.preventDefault(); answer() } }}
            className="w-full rounded-md border-[1.5px] border-line bg-surface px-3 py-2 text-base font-semibold text-ink"
          />
          <div className="flex flex-wrap items-center justify-between gap-2">
            <span className="text-[13px] font-extrabold text-ink-secondary">Câu {idx + 1}/{open.length} · vòng {view.round}/{view.maxRounds}</span>
            <span className="flex gap-2">
              {idx > 0 && <button type="button" className={pillNeutral} onClick={() => { const prev = open[idx - 1]; setDraft(texts[prev.questionId] ?? ''); setIdx(idx - 1) }}>Sửa câu trước</button>}
              <button type="submit" disabled={disabled || !draft.trim()} className={pillPrimary}>{idx + 1 >= open.length ? 'Gửi để Cam chấm' : 'Gửi'}</button>
            </span>
          </div>
        </form>
      )}
    </section>
  )
}
