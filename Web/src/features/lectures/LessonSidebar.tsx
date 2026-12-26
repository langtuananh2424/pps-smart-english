import { Link } from 'react-router'
import type { RoadmapBank, RoadmapFlashcard, RoadmapTopic, SectionItem } from '../home/types'
import type { CourseDetail } from '../courses/types'
import { skillLabel as sectionSkillLabel } from '../exercises/practiceSets/skills'
import { flashcardHref, isSectioned, unitGroups, unitItems, type UnitGroup, type UnitSource } from './unitItems'
import { formatClock, lessonStatus, percentOf, remainingSec, statusLabel, type LessonStatus } from './status'

export interface SideLesson {
  id: number
  title: string
  order: number
  durationSec: number | null
  steps?: boolean
  status: LessonStatus | null // khách không có trạng thái
  remaining: number | null
}

export interface TopicView {
  title: string
  lessons: SideLesson[]
  banks: RoadmapBank[]
  flashcards?: RoadmapFlashcard[]
  topicId?: number
  courseId?: number
  sectioned: boolean // unit có phần học: xếp mục theo groups thay vì bài giảng rồi bài tập
  groups: UnitGroup[]
  items: SectionItem[] // dãy phẳng, để tìm mục kế tiếp
}

const unitView = (t: UnitSource) => ({ sectioned: isSectioned(t), groups: unitGroups(t), items: unitItems(t) })

export function fromRoadmap(t: RoadmapTopic, courseId?: number): TopicView {
  return {
    title: t.title,
    banks: t.banks,
    flashcards: t.flashcards,
    topicId: t.id,
    courseId,
    ...unitView(t),
    lessons: t.lessons.map((l) => ({
      id: l.id,
      title: l.title,
      order: l.order,
      durationSec: l.durationSec,
      steps: l.steps,
      status: lessonStatus(l),
      remaining: remainingSec(l.durationSec, l.maxPositionSec),
    })),
  }
}

// Khách: danh mục công khai không có trạng thái, thứ tự theo vị trí.
export function fromCatalog(d: CourseDetail, topicId: number): TopicView | null {
  const t = d.levels.flatMap((l) => l.topics).find((x) => x.id === topicId)
  if (!t) return null
  return {
    title: t.title,
    banks: [],
    ...unitView(t),
    lessons: t.lessons.map((l, i) => ({ id: l.id, title: l.title, order: i + 1, durationSec: l.durationSec, steps: l.steps, status: null, remaining: null })),
  }
}

const tone: Record<LessonStatus | 'GUEST', string> = {
  DONE: 'bg-success-bg/50 border-line-subtle',
  WATCHING: 'bg-brand-soft border-brand',
  NEW: 'bg-surface border-line-subtle',
  GUEST: 'bg-surface border-line-subtle',
}

function caption(l: SideLesson) {
  const status = l.status
  const parts = [l.steps ? 'Theo bước' : 'Video', l.durationSec != null ? formatClock(l.durationSec) : null]
  if (status === 'WATCHING' && l.remaining != null && l.remaining > 0) parts.push(`Còn ${formatClock(l.remaining)}`)
  else if (status) parts.push(statusLabel[status])
  return parts.filter(Boolean).join(' · ')
}

export function LessonSidebar({
  topic,
  currentId,
  currentStatus,
  activeBankId = null,
  onSelectLesson,
  onSelectBank,
}: {
  topic: TopicView
  currentId: number
  currentStatus: LessonStatus | null
  activeBankId?: number | null
  onSelectLesson?: (lessonId: number) => void
  onSelectBank?: (bankId: number) => void
}) {
  const withLive = topic.lessons.map((l) => (l.id === currentId && currentStatus ? { ...l, status: currentStatus } : l))
  const guest = withLive.every((l) => l.status == null)
  const done = withLive.filter((l) => l.status === 'DONE').length
  const sets = topic.flashcards ?? []
  const totalItems = withLive.length + topic.banks.length + sets.length
  const doneItems = done + sets.filter((s) => s.completed).length
  const pct = percentOf(done, withLive.length)

  const renderLesson = (l: SideLesson) => {
    const current = activeBankId == null && l.id === currentId
    const content = (
      <>
        <span
          className={`grid size-8 shrink-0 place-items-center rounded-full text-xs font-extrabold ${
            current
              ? 'bg-brand text-white'
              : l.status === 'DONE'
                ? 'bg-success-bg text-success-fg'
                : 'bg-page text-ink-secondary'
          }`}
        >
          {l.status === 'DONE' && !current ? '✓' : l.order}
        </span>
        <span className="flex min-w-0 flex-1 flex-col gap-0.5">
          <span className={`truncate text-sm font-extrabold ${current ? 'text-brand-strong' : 'text-ink'}`}>
            Bài {l.order} · {l.title}
          </span>
          <span className={`text-xs font-semibold ${l.status === 'DONE' ? 'text-success-fg' : 'text-ink-muted'}`}>{caption(l)}</span>
        </span>
      </>
    )
    return (
      <li key={`lesson-${l.id}`}>
        {onSelectLesson && l.id === currentId ? (
          <button
            type="button"
            onClick={() => onSelectLesson(l.id)}
            aria-current={current ? 'true' : undefined}
            className={`flex min-h-14 w-full items-center gap-3 rounded-[14px] border p-2.5 text-left ${
              current ? 'border-brand bg-brand-soft' : tone[l.status ?? 'GUEST']
            }`}
          >
            {content}
          </button>
        ) : (
          <Link
            to={`/bai-giang/${l.id}`}
            onClick={() => onSelectLesson?.(l.id)}
            aria-current={current ? 'true' : undefined}
            className={`flex min-h-14 items-center gap-3 rounded-[14px] border p-2.5 ${
              current ? 'border-brand bg-brand-soft' : tone[l.status ?? 'GUEST']
            }`}
          >
            {content}
          </Link>
        )}
      </li>
    )
  }

  const renderBank = (b: RoadmapBank, idx: number) => {
    const current = activeBankId === b.id
    const inner = (
      <>
        <span
          className={`grid size-8 shrink-0 place-items-center rounded-full text-xs font-extrabold ${
            current ? 'bg-brand text-white' : 'bg-subtle text-brand-strong'
          }`}
        >
          BT{idx + 1}
        </span>
        <span className="flex min-w-0 flex-1 flex-col gap-0.5">
          <span className={`truncate text-sm font-extrabold ${current ? 'text-brand-strong' : 'text-ink'}`}>{b.title}</span>
          <span className="text-xs font-semibold text-ink-muted">Bài tập · {b.questionCount} câu</span>
        </span>
      </>
    )
    return (
      <li key={`bank-${b.id}`}>
        {onSelectBank ? (
          <button
            type="button"
            onClick={() => onSelectBank(b.id)}
            aria-current={current ? 'true' : undefined}
            className={`flex min-h-14 w-full items-center gap-3 rounded-[14px] border p-2.5 text-left ${
              current ? 'border-brand bg-brand-soft' : 'border-line-subtle bg-surface hover:bg-page'
            }`}
          >
            {inner}
          </button>
        ) : (
          <Link
            to={`/bai-tap/${b.id}`}
            aria-current={current ? 'true' : undefined}
            className={`flex min-h-14 items-center gap-3 rounded-[14px] border p-2.5 ${
              current ? 'border-brand bg-brand-soft' : 'border-line-subtle bg-surface hover:bg-page'
            }`}
          >
            {inner}
          </Link>
        )}
      </li>
    )
  }

  const lessonById = new Map(withLive.map((l) => [l.id, l]))
  const bankIdx = new Map(topic.banks.map((b, i) => [b.id, i]))
  const renderItem = (it: SectionItem) => {
    if (it.kind === 'LESSON') {
      const l = lessonById.get(it.id)
      return l && renderLesson(l)
    }
    if (it.kind === 'FLASHCARD') {
      const f = sets.find((s) => s.id === it.id)
      return f && (
        <li key={`set-${f.id}`}>
          <Link
            to={flashcardHref(f.id, topic.courseId ?? 0, topic.topicId ?? 0)}
            className="flex min-h-14 items-center gap-3 rounded-[14px] border border-line-subtle bg-surface p-2.5 hover:bg-page"
          >
            <span className={`grid size-8 shrink-0 place-items-center rounded-full text-xs font-extrabold ${f.completed ? 'bg-success-bg text-success-fg' : 'bg-subtle text-brand-strong'}`}>
              {f.completed ? '✓' : 'TT'}
            </span>
            <span className="flex min-w-0 flex-1 flex-col gap-0.5">
              <span className="truncate text-sm font-extrabold text-ink">{f.title}</span>
              <span className="text-xs font-semibold text-ink-muted">Thẻ từ · {f.cardCount} thẻ</span>
            </span>
          </Link>
        </li>
      )
    }
    const idx = bankIdx.get(it.id)
    return idx != null && renderBank(topic.banks[idx], idx)
  }

  return (
    <aside
      aria-label="Bài trong chủ đề"
      className="flex flex-col overflow-hidden rounded-[20px] border-[1.5px] border-line bg-surface shadow-edge-card lg:self-start"
    >
      <div className="flex flex-col gap-2 border-b border-line bg-reward-bg p-4">
        <p className="text-[11px] font-extrabold uppercase tracking-wide text-brand-strong">Lộ trình chủ đề</p>
        <h2 className="text-lg font-black leading-6 text-ink">
          {topic.title}
          <span className="lg:hidden">{guest ? '' : ` · Đã xem ${done} / ${withLive.length} bài`}</span>
        </h2>
        {!guest && (
          <div className="flex items-center gap-2.5">
            <span className="rounded-full bg-surface px-2.5 py-0.5 text-[11px] font-extrabold text-brand-strong">
              {doneItems}/{totalItems} mục
            </span>
            <div className="h-2 flex-1 overflow-hidden rounded-full bg-surface">
              <div className="h-full rounded-full bg-brand" style={{ width: `${pct}%` }} />
            </div>
            <span className="text-xs font-black text-brand-strong">{pct}%</span>
          </div>
        )}
      </div>

      <ol className="flex flex-col gap-2.5 p-3">
        {topic.sectioned
          ? topic.groups.map((g) => (
              <li key={g.id ?? 'other'} className="flex flex-col gap-2.5">
                <h3 className="flex items-center gap-2 px-1 pt-1 text-[11px] font-extrabold uppercase tracking-wide text-ink-secondary">
                  {g.title ?? 'Khác'}
                  {g.skill && <span className="rounded-full bg-subtle px-2 py-0.5 normal-case text-brand-strong">{sectionSkillLabel(g.skill)}</span>}
                </h3>
                <ol className="flex flex-col gap-2.5">{g.items.map(renderItem)}</ol>
              </li>
            ))
          : [...withLive.map(renderLesson), ...topic.banks.map(renderBank)]}
      </ol>
    </aside>
  )
}
