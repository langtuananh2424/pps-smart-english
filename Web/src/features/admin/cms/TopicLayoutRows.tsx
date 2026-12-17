import type { ReactNode } from 'react'
import { Icon } from '../../../components/Icon'
import { staffIcon } from '../../../components/staff'
import { skillLabel } from '../../exercises/practiceSets/skills'
import type { LayoutItem, LessonView, TopicNode } from './api'
import { StatusPill } from './ui'

const head = 'flex min-h-8 flex-wrap items-baseline gap-x-2 bg-page py-1 pl-[64px] pr-3 text-[12px] font-extrabold text-ink-secondary'

// Chủ đề có phần học: tiêu đề phần rồi các mục đúng thứ tự bố cục; bộ bài tập là mục độc lập một dòng.
export function TopicLayoutRows({ node, renderLesson }: { node: TopicNode; renderLesson: (l: LessonView) => ReactNode }) {
  const layout = node.layout
  if (!layout || layout.sections.length === 0) return null
  const lessons = new Map(node.lessons.map((l) => [l.id, l]))
  const banks = new Map((node.banks ?? []).map((b) => [b.id, b]))
  const row = (it: LayoutItem) => {
    if (it.kind === 'LESSON') {
      const l = lessons.get(it.id)
      return l && <div key={`l-${it.id}`}>{renderLesson(l)}</div>
    }
    const b = banks.get(it.id)
    return (
      b && (
        <div key={`b-${it.id}`} className="flex min-h-9 items-center gap-2 py-1 pl-[64px] pr-3">
          <Icon src={staffIcon.exercises} size={16} className="shrink-0 text-ink-secondary" />
          <span className="min-w-0 flex-1 break-words text-[13px] text-ink">{b.title}</span>
          <StatusPill status={b.status} />
        </div>
      )
    )
  }
  return (
    <>
      {layout.sections.map((s) => (
        <div key={s.id ?? s.title}>
          <div className={head}>
            <span className="text-ink">{s.title}</span>
            {s.skill && <span>{skillLabel(s.skill)}</span>}
            <span className="font-semibold text-ink-muted">{s.items.length} mục</span>
          </div>
          {s.items.map(row)}
        </div>
      ))}
      {layout.unsectioned.length > 0 && (
        <div>
          <div className={head}>
            <span className="text-ink">Chưa xếp phần</span>
            <span className="font-semibold text-ink-muted">{layout.unsectioned.length} mục</span>
          </div>
          {layout.unsectioned.map(row)}
        </div>
      )}
    </>
  )
}
