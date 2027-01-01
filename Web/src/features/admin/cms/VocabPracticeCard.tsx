import { useState } from 'react'
import { Button } from '../../../components/staff'
import type { VocabQuestion } from '../../flashcards/practiceApi'
import { taskTitle } from '../../flashcards/VocabTask'
import { Loading, RetryError } from '../ui'
import { usePracticePreview, type PracticeReadiness } from './flashcardApi'

const correctMark = 'font-extrabold text-success-fg'

// Một câu kèm đáp án, dạng gọn để người soạn soát nhanh xem có hai đáp án cùng đúng không.
function PreviewQuestion({ q }: { q: VocabQuestion }) {
  const r = q.result
  const text = (id?: number) => q.options?.find((o) => o.id === id)?.text
  return (
    <li className="min-w-0 break-words rounded-[8px] border border-line p-2 text-[13px] text-ink">
      <p className="text-xs font-bold text-ink-secondary">{taskTitle[q.kind]}</p>
      {q.kind === 'MATCH' && (
        <ul>
          {q.items?.map((i) => (
            <li key={i.id}>
              {i.text} → <span className={correctMark}>{text(r?.matches?.[String(i.id)])}</span>
            </li>
          ))}
        </ul>
      )}
      {(q.kind === 'SPELL' || q.kind === 'GAP') && (
        <p>
          {q.meaning}
          {q.sentence && `: ${q.sentence}`} → <span className={correctMark}>{r?.text}</span>
        </p>
      )}
      {(q.kind === 'MEANING_CHOICE' || q.kind === 'IMAGE_CHOICE' || q.kind === 'LISTEN_CHOICE') && (
        <>
          <p className="font-bold">{q.word ?? `Nghe: ${r?.words[0]?.word ?? ''}`}</p>
          <ul className="flex flex-wrap gap-x-4 gap-y-1">
            {q.options?.map((o) => (
              <li key={o.id} className={`flex items-center gap-1.5 ${o.id === r?.option ? correctMark : ''}`}>
                {o.imageUrl && <img src={o.imageUrl} alt="" className="size-10 rounded-[6px] object-cover" />}
                {o.text}
                {o.id === r?.option && ' ✓'}
              </li>
            ))}
          </ul>
        </>
      )}
    </li>
  )
}

function PracticePreview({ setId }: { setId: number }) {
  const p = usePracticePreview(setId)
  if (p.isPending) return <Loading />
  if (!p.data) return <RetryError error={p.error} onRetry={() => p.refetch()} />
  if (!p.data.length) return <p className="text-xs text-ink-muted">Chưa đủ từ để sinh câu.</p>
  return (
    <div className="flex flex-col gap-2">
      <ol aria-label="Câu luyện thử" className="flex flex-col gap-2">
        {p.data.map((q) => (
          <PreviewQuestion key={q.id} q={q} />
        ))}
      </ol>
      <p className="text-xs text-ink-secondary">Thấy hai đáp án cùng đúng thì sửa nghĩa trên thẻ cho khác nhau.</p>
      <Button disabled={p.isFetching} onClick={() => void p.refetch()} className="self-start">
        Đổi câu khác
      </Button>
    </div>
  )
}

interface Props {
  setId: number
  enabled: boolean
  cardCount: number
  data: PracticeReadiness
  busy: boolean
  onToggle: (enabled: boolean) => void
}

// FR-LMS-08: bật bài luyện tự sinh, xem bộ thẻ có đủ dữ liệu cho dạng nào và soát câu mẫu.
export function VocabPracticeCard({ setId, enabled, cardCount, data, busy, onToggle }: Props) {
  const [open, setOpen] = useState(false)
  return (
    <section aria-label="Luyện từ" className="flex flex-col gap-2 rounded-[10px] border border-line p-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <label className="flex min-h-9 items-center gap-2 text-[13px] font-extrabold text-ink">
          <input
            type="checkbox"
            role="switch"
            checked={enabled}
            disabled={busy || (!enabled && !data.enough)}
            onChange={(e) => onToggle(e.target.checked)}
            className="size-5 accent-[#c2410c]"
          />
          Luyện từ
        </label>
        <Button onClick={() => setOpen((v) => !v)}>{open ? 'Ẩn câu thử' : 'Xem thử'}</Button>
      </div>
      <p className="text-xs text-ink-secondary">
        {cardCount} thẻ · {data.images} ảnh · {data.audios} audio · {data.examples} ví dụ dùng được
      </p>
      {!data.enough && (
        <p role={enabled ? 'alert' : undefined} className={`text-xs font-bold ${enabled ? 'text-danger-fg' : 'text-ink-secondary'}`}>
          Cần ít nhất {data.minCards} thẻ khác nghĩa{enabled ? '. Học viên tạm thời không thấy nút luyện.' : ' để bật.'}
        </p>
      )}
      {open && <PracticePreview setId={setId} />}
    </section>
  )
}
