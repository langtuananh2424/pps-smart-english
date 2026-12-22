import { Link } from 'react-router'
import { skillLabel } from '../exercises/practiceSets/skills'
import { formatBand } from './format'
import type { SkillCourse, SkillNeed } from './types'

// Lý do gợi ý (D-229): mỗi gợi ý nêu kỹ năng nào cần và vì sao.
export function needText(n: SkillNeed, comprehensive: boolean) {
  const skill = skillLabel(n.skill)
  if (n.reason === 'WANTS_TO_IMPROVE') return `Bạn muốn cải thiện ${skill}`
  const low = `${skill} của bạn ~${formatBand(n.band)}, thấp hơn band tổng`
  return comprehensive ? `${low}. Chưa có khóa luyện riêng ${skill}, khóa này củng cố nền ở band ${formatBand(n.band)}` : low
}

// Khối "Luyện thêm theo kỹ năng" dưới gợi ý chính; không có khóa phù hợp thì không hiện.
export function SkillSuggestions({ items }: { items: SkillCourse[] }) {
  if (items.length === 0) return null
  return (
    <div className="relative flex flex-col gap-2 rounded-[22px] bg-surface p-3 lg:mt-5 lg:rounded-lg lg:px-6 lg:py-4">
      <h3 className="text-base font-black text-ink">Luyện thêm theo kỹ năng</h3>
      <ul className="flex flex-col gap-2">
        {items.map((s) => (
          <li key={s.course.slug} className="flex flex-col gap-1 border-t border-line-subtle pt-2 first:border-t-0 first:pt-0 lg:flex-row lg:items-center lg:justify-between lg:gap-4">
            <div className="flex flex-col gap-0.5">
              <Link to={`/khoa-hoc/${s.course.slug}`} className="min-h-6 font-extrabold text-brand-strong underline">
                {s.course.title}
              </Link>
              {s.needs.map((n) => (
                <p key={`${n.skill}-${n.reason}`} className="text-sm font-semibold text-ink-secondary">
                  {needText(n, s.comprehensive)}
                </p>
              ))}
            </div>
            {s.course.trialLessonCount > 0 && (
              <span className="self-start rounded-full bg-reward-bg px-2.5 py-[3px] text-xs font-extrabold text-reward-fg lg:self-center">
                Học thử {s.course.trialLessonCount} bài
              </span>
            )}
          </li>
        ))}
      </ul>
    </div>
  )
}
