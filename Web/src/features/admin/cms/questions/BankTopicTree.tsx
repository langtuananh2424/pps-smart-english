import { useState } from 'react'
import { Icon } from '../../../../components/Icon'
import { staffIcon } from '../../../../components/staff'
import { skillName } from '../../../exercises/format'
import { ACTIVE } from '../../StaffTree'
import { RetryError } from '../../ui'
import { useCourseTree } from './api'
import type { Counts } from './bankCounts'
import type { CourseView } from './types'

const SKILL_ICON: Record<string, string> = {
  LISTENING: staffIcon.skillListening,
  SPEAKING: staffIcon.skillSpeaking,
  WRITING: staffIcon.edit,
  READING: staffIcon.typeTheory,
  GRAMMAR_VOCAB: staffIcon.typeGrammar,
}

// Nhãn kỹ năng của topic (D-58): icon + chữ ngắn; null thì không hiện.
// compact: chỉ icon (tên kỹ năng ở title), dùng trong cây để tên chủ đề không bị bóp hẹp.
export function SkillChip({ skill, compact }: { skill?: string | null; compact?: boolean }) {
  if (!skill) return null
  return (
    <span title={skillName[skill] ?? skill} className="inline-flex shrink-0 items-center gap-1 text-[12px] font-semibold opacity-80">
      <Icon src={SKILL_ICON[skill] ?? staffIcon.typeTheory} size={14} />
      {compact ? <span className="sr-only">{skillName[skill] ?? skill}</span> : (skillName[skill] ?? skill)}
    </span>
  )
}

function Chevron({ open }: { open: boolean }) {
  return (
    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" className={`shrink-0 transition-transform ${open ? 'rotate-90' : ''}`}>
      <path d="M9 6l6 6-6 6" />
    </svg>
  )
}

const Count = ({ n }: { n: number }) => <span className="shrink-0 text-[12px] font-bold tabular-nums opacity-80">{n}</span>
const GROUP = 'flex min-h-12 w-full items-center gap-2 rounded-md px-2 text-left text-[14px] font-bold text-ink transition-colors hover:bg-brand-soft hover:text-brand-strong md:min-h-10'
const GUIDE = 'ml-4 flex flex-col gap-0.5 border-l-2 border-line pl-2'

const has = (text: string, f: string) => text.toLowerCase().includes(f)

interface NodeProps {
  course: CourseView
  counts: Counts
  topic: string
  filter: string
  expanded: boolean
  onToggle: () => void
  onPick: (courseId: number, topicId: number) => void
}

// Khóa học: nạp cây khi mở (hoặc khi đang lọc, để tìm được theo tên chủ đề).
function CourseNode({ course, counts, topic, filter, expanded, onToggle, onPick }: NodeProps) {
  const [closedLevels, setClosedLevels] = useState<Set<number>>(new Set())
  const tree = useCourseTree(expanded || filter ? String(course.id) : '')
  const courseHit = !filter || has(course.title, filter)
  const levels = (tree.data?.levels ?? [])
    .map((l) => ({ ...l, topics: l.topics.filter((t) => courseHit || has(t.topic.title, filter) || has(l.level.title, filter)) }))
    .filter((l) => l.topics.length > 0)
  if (filter && !courseHit && levels.length === 0) return null
  const open = expanded || (!!filter && levels.length > 0)
  const listId = `bank-tree-course-${course.id}`
  const flip = (id: number) => setClosedLevels((s) => { const n = new Set(s); if (n.has(id)) n.delete(id); else n.add(id); return n })
  // D-215: khóa chỉ có 1 cấp độ (đếm trên dữ liệu gốc) thì bỏ dòng cấp độ.
  const single = tree.data?.levels.length === 1

  const topicList = (l: (typeof levels)[number], id?: string, hide?: boolean) => (
    <ul id={id} hidden={hide} className={GUIDE}>
      {l.topics.map(({ topic: t }) => {
        const n = counts.topic(t.id)
        const active = String(t.id) === topic
        return (
          <li key={t.id}>
            <button
              type="button"
              aria-current={active ? 'true' : undefined}
              onClick={() => onPick(course.id, t.id)}
              className={`flex min-h-12 w-full items-center gap-2 rounded-md px-3 py-1.5 text-left text-[14px] leading-5 transition-colors md:min-h-10 ${active ? `${ACTIVE} font-bold` : 'font-semibold text-ink hover:bg-brand-soft hover:text-brand-strong'}`}
            >
              <span className="min-w-0 flex-1">{t.title}</span>
              <SkillChip skill={t.skill} compact />
              {n === 0 ? <span role="img" aria-label="Chưa có bộ câu hỏi" title="Chưa có bộ câu hỏi" className="size-2.5 shrink-0 rounded-full bg-reward-star ring-1 ring-ink-muted/40" /> : <Count n={n} />}
            </button>
          </li>
        )
      })}
    </ul>
  )

  return (
    <li>
      <button type="button" aria-expanded={open} aria-controls={listId} onClick={onToggle} className={`${GROUP} text-brand-strong`}>
        <Chevron open={open} />
        <span className="min-w-0 flex-1">{course.title}</span>
        <Count n={counts.course(course.id)} />
      </button>
      <div id={listId} hidden={!open}>
        {tree.isError && <RetryError error={tree.error} onRetry={() => tree.refetch()} />}
        {tree.isPending && open && <p className="px-3 py-2 text-[13px] text-ink-secondary">Đang tải...</p>}
        {single && levels[0] ? <div className="mb-1">{topicList(levels[0])}</div> : (
          <ul className={`mb-1 ${GUIDE}`}>
            {levels.map((l) => {
              const lvOpen = !closedLevels.has(l.level.id)
              const lvId = `bank-tree-level-${l.level.id}`
              return (
                <li key={l.level.id}>
                  <button type="button" aria-expanded={lvOpen} aria-controls={lvId} onClick={() => flip(l.level.id)} className={GROUP}>
                    <Chevron open={lvOpen} />
                    <span className="min-w-0 flex-1">{l.level.title}</span>
                    <Count n={l.topics.reduce((s, t) => s + counts.topic(t.topic.id), 0)} />
                  </button>
                  {topicList(l, lvId, !lvOpen)}
                </li>
              )
            })}
          </ul>
        )}
      </div>
    </li>
  )
}

interface SectionProps extends Omit<NodeProps, 'course' | 'expanded' | 'onToggle'> {
  id: string
  title: string
  courses: CourseView[]
  open: Set<number>
  onFlip: (id: number) => void
}

// Mục "Khóa có lớp" / "Khóa tự học". Danh sách rỗng (không khóa nào khớp lọc) thì ẩn cả mục
// bằng CSS: CourseNode tự trả null nên mục cha không biết; display none ẩn luôn khỏi trình đọc màn hình.
function Section({ id, title, courses, open, onFlip, ...rest }: SectionProps) {
  if (courses.length === 0) return null
  return (
    <div className="has-[>ul:empty]:hidden">
      <h3 id={id} className="px-2 pb-1 pt-2 text-[12px] font-bold uppercase tracking-wider text-ink-secondary">{title}</h3>
      <ul className="flex flex-col gap-0.5" aria-labelledby={id}>
        {courses.map((c) => (
          <CourseNode key={c.id} course={c} expanded={open.has(c.id)} onToggle={() => onFlip(c.id)} {...rest} />
        ))}
      </ul>
    </div>
  )
}

interface TreeProps {
  courses: CourseView[]
  counts: Counts
  course: string
  topic: string
  filter: string
  onFilter: (v: string) => void
  onPick: (courseId: number, topicId: number) => void
}

// Cây Khóa học → Cấp độ → Chủ đề cùng kiểu với menu bên (StaffTree); chọn chủ đề đổi URL.
export function BankTopicTree({ courses, counts, course, topic, filter, onFilter, onPick }: TreeProps) {
  const [open, setOpen] = useState<Set<number>>(() => new Set(course ? [Number(course)] : []))
  const f = filter.trim().toLowerCase()
  const flip = (id: number) => setOpen((s) => { const n = new Set(s); if (n.has(id)) n.delete(id); else n.add(id); return n })
  const classBased = courses.filter((c) => c.deliveryMode === 'CLASS_BASED')
  const selfPaced = courses.filter((c) => c.deliveryMode !== 'CLASS_BASED')
  return (
    <div className="flex flex-col gap-2">
      <input
        type="search"
        aria-label="Tìm khóa học hoặc chủ đề"
        placeholder="Tìm khóa học, chủ đề"
        maxLength={100}
        value={filter}
        onChange={(e) => onFilter(e.target.value)}
        className="min-h-12 w-full rounded-[8px] border border-line bg-surface px-3 text-[14px] text-ink placeholder:text-ink-secondary focus-visible:outline-2 focus-visible:outline-brand md:min-h-10"
      />
      <div role="group" aria-label="Cây khóa học" className="flex flex-col gap-1">
        <Section id="bank-tree-class" title="Khóa có lớp" courses={classBased} open={open} onFlip={flip} counts={counts} topic={topic} filter={f} onPick={onPick} />
        <Section id="bank-tree-self" title="Khóa tự học" courses={selfPaced} open={open} onFlip={flip} counts={counts} topic={topic} filter={f} onPick={onPick} />
      </div>
    </div>
  )
}
