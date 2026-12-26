import { pillNeutral, pillPrimary } from '../practice/questions/ui'
import { SKILL_TITLE } from './labels'
import { PlaceDialog } from './PlaceDialog'
import type { missingIn, SkillPart } from './sections'

interface Props {
  part: SkillPart
  missing: ReturnType<typeof missingIn>
  nextLabel: string
  onGo: (questionId: number) => void
  onNext: () => void
  onClose: () => void
}

// Audio của Part đã hết mà còn câu trống: xem lại hoặc sang Part sau.
export function UnansweredDialog({ part, missing, nextLabel, onGo, onNext, onClose }: Props) {
  return (
    <PlaceDialog role="alertdialog" labelledBy="unanswered-title" onClose={onClose}>
      <h2 id="unanswered-title" className="text-[26px] font-black leading-tight text-ink">Còn {missing.length} câu chưa làm</h2>
      <p className="mt-2 font-semibold text-ink">{SKILL_TITLE[part.skill] ?? part.skill} Part {part.no} đã phát xong.</p>
      <ul className="mt-4 flex flex-wrap justify-center gap-1.5">
        {missing.map(({ q, n }) => (
          <li key={q.id}>
            <button type="button" aria-label={`Câu ${n}, chưa làm`} onClick={() => onGo(q.id)} className="size-11 rounded-[12px] border-2 border-dashed border-[#a9b0bd] bg-surface font-extrabold text-ink">{n}</button>
          </li>
        ))}
      </ul>
      <div className="mt-5 flex flex-wrap justify-center gap-2.5">
        <button type="button" data-autofocus onClick={() => (missing.length ? onGo(missing[0].q.id) : onClose())} className={pillPrimary}>Xem lại</button>
        <button type="button" onClick={onNext} className={pillNeutral}>{nextLabel}</button>
      </div>
    </PlaceDialog>
  )
}
