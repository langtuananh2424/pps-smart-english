import { CamMascot } from '../gamification/cam/CamMascot'
import { isAnswerable, isAnswered } from '../practice/questions/registry'
import { pillNeutral, pillPrimary } from '../practice/questions/ui'
import type { Answers } from '../practice/types'
import { SKILL_TITLE } from './labels'
import { PlaceDialog } from './PlaceDialog'
import type { SkillPart } from './sections'

interface Props {
  parts: SkillPart[]
  answers: Answers
  flags: number[]
  busy: boolean
  waiting: boolean
  error: string | null
  submitLabel?: string
  note?: string
  onGo: (questionId: number) => void
  onSubmit: () => void
  onClose: () => void
}

// Xem lại theo kỹ năng trước khi nộp: đã làm, chưa làm, đang đánh dấu.
export function ReviewDialog({ parts, answers, flags, busy, waiting, error, submitLabel = 'Nộp bài', note = 'Nộp bài để xem trình độ của bạn.', onGo, onSubmit, onClose }: Props) {
  const all = parts.flatMap((p) => p.questions.map((q, i) => ({ q, n: p.first + i + 1, skill: p.skill })))
  const done = (x: (typeof all)[number]) => isAnswered(x.q.type, answers[x.q.id])
  const missing = all.filter((x) => isAnswerable(x.q.type) && !done(x))
  const marked = all.filter((x) => flags.includes(x.q.id)).length
  const skills = [...new Set(all.map((x) => x.skill))]
  return (
    <PlaceDialog role="alertdialog" labelledBy="review-title" locked={busy} onClose={onClose}>
      <CamMascot mood={missing.length ? 'thinking' : 'celebrate'} className="mx-auto size-[110px] object-contain" />
      <h2 id="review-title" className="mt-1.5 text-[26px] font-black leading-tight text-ink">
        {missing.length ? `Còn ${missing.length} câu chưa làm` : `Bạn đã làm hết ${all.length} câu`}
      </h2>
      <p className="mt-2 font-semibold text-ink">
        {missing.length || marked ? `Bấm vào số để quay lại câu đó.${marked ? ` ${marked} câu đang đánh dấu.` : ''}` : note}
      </p>
      <div className="mt-4 text-left">
        {skills.map((s) => (
          <div key={s} className="mb-3.5">
            <h3 className="mb-1.5 text-[17px] font-black text-ink">{SKILL_TITLE[s] ?? s}</h3>
            <ul className="flex flex-wrap gap-1.5">
              {all.filter((x) => x.skill === s).map((x) => (
                <li key={x.q.id}>
                  <button
                    type="button"
                    disabled={busy}
                    onClick={() => onGo(x.q.id)}
                    aria-label={`Câu ${x.n}${done(x) ? '' : ', chưa làm'}${flags.includes(x.q.id) ? ', đã đánh dấu' : ''}`}
                    className={`relative size-11 rounded-[12px] font-extrabold text-ink ${done(x) ? 'bg-[#e6e9ee]' : 'border-2 border-dashed border-[#a9b0bd] bg-surface'}`}
                  >
                    {x.n}
                    {flags.includes(x.q.id) && <span aria-hidden className="absolute -right-0.5 -top-0.5 size-3 rounded-full border-2 border-white bg-[#ffc233]" />}
                  </button>
                </li>
              ))}
            </ul>
          </div>
        ))}
      </div>
      {waiting && <p role="status" className="mb-3 text-sm font-bold text-ink">Mất mạng: bài sẽ được nộp ngay khi có mạng.</p>}
      {error && <p role="alert" className="mb-3 text-sm font-bold text-danger">{error}</p>}
      <div className="flex flex-wrap justify-center gap-2.5">
        {busy ? (
          <button type="button" disabled className={pillPrimary}>Đang nộp…</button>
        ) : missing.length ? (
          <>
            <button type="button" data-autofocus onClick={() => onGo(missing[0].q.id)} className={pillPrimary}>Làm câu {missing[0].n}</button>
            <button type="button" onClick={onSubmit} className={pillNeutral}>Vẫn nộp</button>
          </>
        ) : (
          <>
            <button type="button" data-autofocus onClick={onSubmit} className={pillPrimary}>{submitLabel}</button>
            <button type="button" onClick={onClose} className={pillNeutral}>Làm tiếp</button>
          </>
        )}
      </div>
    </PlaceDialog>
  )
}
