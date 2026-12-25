import { CamMascot } from '../gamification/cam/CamMascot'
import { pillPrimary } from '../practice/questions/ui'
import { SKILL_TITLE } from './labels'
import { PlaceDialog } from './PlaceDialog'

interface Props {
  skill: string
  from: string
  parts: number
  questions: number
  onStart: () => void
  onClose: () => void
}

export function SkillIntro({ skill, from, parts, questions, onStart, onClose }: Props) {
  const name = SKILL_TITLE[skill] ?? skill
  return (
    <PlaceDialog labelledBy="skill-intro" onClose={onClose}>
      <CamMascot mood="happy" className="mx-auto size-[120px] object-contain" />
      <h2 id="skill-intro" className="mt-1.5 text-[26px] font-black leading-tight text-ink">Tiếp theo là {name}</h2>
      <p className="mt-2 font-semibold text-ink">{parts} part, {questions} câu. Bạn vẫn quay lại {SKILL_TITLE[from] ?? from} được. Đồng hồ vẫn chạy.</p>
      <button type="button" data-autofocus onClick={onStart} className={`${pillPrimary} mt-4`}>Bắt đầu {name}</button>
    </PlaceDialog>
  )
}
