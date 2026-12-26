import { skillLabel, skillTone, type PracticeSkill } from './skills'

// Ảnh bìa 16:9; thiếu ảnh thì ô màu theo kỹ năng.
export function SetCover({ skill, url, className = '' }: { skill: PracticeSkill; url: string | null; className?: string }) {
  return url ? (
    <img src={url} alt="" className={`aspect-video w-full rounded-md object-cover ${className}`} />
  ) : (
    <div aria-hidden="true" className={`grid aspect-video w-full place-items-center rounded-md text-lg font-black ${skillTone[skill] ?? skillTone.GRAMMAR} ${className}`}>
      {skillLabel(skill)}
    </div>
  )
}
