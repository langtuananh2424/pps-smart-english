import { Link } from 'react-router'
import { skillLabel } from '../exercises/practiceSets/skills'
import type { RoadmapBank, RoadmapFlashcard, RoadmapLesson, RoadmapTopic } from '../home/types'
import { LessonCard } from './LessonCard'
import { itemHref, unitGroups } from './unitItems'

function BankCard({ bank, href }: { bank: RoadmapBank; href: string }) {
  return (
    <div className="relative flex items-center gap-3 rounded-lg border border-line bg-surface p-2.5 shadow-edge-card lg:gap-3.5">
      <span aria-hidden="true" className="grid h-[52px] w-[86px] shrink-0 place-items-center rounded-sm bg-subtle text-sm font-black text-brand-strong lg:h-16 lg:w-[120px]">
        Bài tập
      </span>
      <div className="flex min-w-0 flex-1 flex-col gap-1">
        <h3 className="text-base font-black leading-[21px] text-ink">
          <Link to={href} className="after:absolute after:inset-0 after:rounded-lg">
            {bank.title}
          </Link>
        </h3>
        <span className="text-sm font-semibold text-ink-secondary">Bài tập · {bank.questionCount} câu</span>
      </div>
    </div>
  )
}

function FlashcardCard({ set, href }: { set: RoadmapFlashcard; href: string }) {
  return (
    <div className="relative flex items-center gap-3 rounded-lg border border-line bg-surface p-2.5 shadow-edge-card lg:gap-3.5">
      <span aria-hidden="true" className="grid h-[52px] w-[86px] shrink-0 place-items-center rounded-sm bg-subtle text-sm font-black text-brand-strong lg:h-16 lg:w-[120px]">
        Thẻ từ
      </span>
      <div className="flex min-w-0 flex-1 flex-col gap-1">
        <h3 className="break-words text-base font-black leading-[21px] text-ink">
          <Link to={href} className="after:absolute after:inset-0 after:rounded-lg">
            {set.title}
          </Link>
        </h3>
        <span className={`text-sm font-semibold ${set.completed ? 'text-success-fg' : 'text-ink-secondary'}`}>
          Thẻ từ · {set.cardCount} thẻ{set.completed && ' · Đã xong'}
        </span>
      </div>
    </div>
  )
}

// Unit có phần học (FR-LMS-06): từng phần có tiêu đề, mục xen kẽ bài giảng và bộ bài tập đúng thứ tự.
// Đang tìm/lọc (narrowed): chỉ bài giảng khớp, phần rỗng ẩn.
export function SectionedBody({ topic, lessons, narrowed, courseId }: { topic: RoadmapTopic; lessons: RoadmapLesson[]; narrowed: boolean; courseId: number }) {
  const lessonById = new Map(lessons.map((l) => [l.id, l]))
  const bankById = new Map(topic.banks.map((b) => [b.id, b]))
  const setById = new Map((topic.flashcards ?? []).map((f) => [f.id, f]))
  const groups = unitGroups(topic)
    .map((g) => ({ ...g, items: narrowed ? g.items.filter((i) => i.kind === 'LESSON' && lessonById.has(i.id)) : g.items }))
    .filter((g) => g.items.length > 0)
  if (!groups.length) return <p className="text-sm font-semibold text-ink-secondary">{narrowed ? 'Không có bài giảng khớp.' : 'Chưa có mục nào.'}</p>
  return (
    <div className="flex flex-col gap-5">
      {groups.map((g) => (
        <section key={g.id ?? 'other'} aria-label={g.title ?? 'Khác'} className="flex flex-col gap-3">
          <h3 className="flex flex-wrap items-center gap-2 text-base font-black text-ink">
            {g.title ?? 'Khác'}
            {g.skill && <span className="rounded-full bg-subtle px-2.5 py-0.5 text-xs font-extrabold text-brand-strong">{skillLabel(g.skill)}</span>}
          </h3>
          <ul className="flex flex-col gap-3">
            {g.items.map((it) => {
              if (it.kind === 'LESSON') {
                const l = lessonById.get(it.id)
                return l && <li key={`l-${it.id}`}><LessonCard lesson={l} /></li>
              }
              if (it.kind === 'FLASHCARD') {
                const f = setById.get(it.id)
                return f && <li key={`f-${it.id}`}><FlashcardCard set={f} href={itemHref(topic, it, courseId, topic.id)} /></li>
              }
              const b = bankById.get(it.id)
              return b && <li key={`b-${it.id}`}><BankCard bank={b} href={itemHref(topic, it, courseId, topic.id)} /></li>
            })}
          </ul>
        </section>
      ))}
    </div>
  )
}
