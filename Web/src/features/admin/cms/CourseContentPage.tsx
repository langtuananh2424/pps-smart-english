import { useMemo, useState } from 'react'
import { useParams } from 'react-router'
import { Icon } from '../../../components/Icon'
import { Button, ButtonLink, PageHeader, SearchInput, Select, staffIcon } from '../../../components/staff'
import type { Skill } from '../../home/types'
import { skillLabel } from '../../lectures/status'
import { Loading, RetryError, WriteError } from '../ui'
import { cmsWrites, LESSON_TYPE_HINT, LESSON_TYPE_OPTIONS, lessonTypeLabel, TOPIC_SKILL_OPTIONS, useCmsWrite, useCourseTree, type LessonView, type LevelNode, type TopicNode } from './api'
import { LessonBanksCard } from './LessonBanksCard'
import { LessonEditModal } from './LessonPages'
import { NodeForm, type FieldDef } from './NodeForm'
import { TopicLayoutDialog } from './TopicLayoutDialog'
import { FlashcardSetDialog } from './FlashcardSetDialog'
import { TopicLayoutRows } from './TopicLayoutRows'
import { GRID, NodeRow, TreeOpen } from './NodeRow'
import { useMyPermissions } from '../api'
import { BankEditorModal, useBankModal } from './questions/BankEditorModal'
import { COURSES, courseUrl, StatusPill } from './ui'

export const lessonFields: FieldDef[] = [
  { name: 'title', label: 'Tên bài giảng', required: true },
  { name: 'type', label: 'Loại bài', kind: 'select', options: LESSON_TYPE_OPTIONS, required: true, hint: LESSON_TYPE_HINT },
  { name: 'videoRef', label: 'Video YouTube (mã hoặc URL)' },
  { name: 'durationSec', label: 'Thời lượng (giây)', kind: 'number' },
]
const levelFields: FieldDef[] = [
  { name: 'code', label: 'Mã cấp độ', required: true },
  { name: 'title', label: 'Tên cấp độ', required: true },
]
const SKILL_HINT = 'Học viên lọc bài theo kỹ năng này. Chủ đề gồm nhiều kỹ năng thì để “Không chọn”. Khóa IELTS: chọn Nghe, Đọc, Viết hoặc Nói thì bài tập mới mở bằng màn thi IELTS.'
const topicFields: FieldDef[] = [
  { name: 'title', label: 'Tên chủ đề', required: true },
  { name: 'skill', label: 'Kỹ năng', kind: 'select', options: TOPIC_SKILL_OPTIONS, hint: SKILL_HINT },
  { name: 'isFreeTrial', label: 'Học thử miễn phí', kind: 'check' },
]

const LESSON_ICON: Record<string, string> = {
  THEORY: staffIcon.typeTheory,
  VOCABULARY: staffIcon.typeVocabulary,
  GRAMMAR: staffIcon.typeGrammar,
  SKILLS: staffIcon.typeSkills,
  REVIEW: staffIcon.typeReview,
}
const SKILL_ICON: Record<string, string> = {
  LISTENING: staffIcon.skillListening,
  SPEAKING: staffIcon.skillSpeaking,
  WRITING: staffIcon.edit,
  READING: staffIcon.typeTheory,
  GRAMMAR_VOCAB: staffIcon.typeGrammar,
}

interface Filter { q: string; type: string; status: string }
const matches = (l: LessonView, f: Filter) =>
  (!f.q || l.title.toLowerCase().includes(f.q.toLowerCase())) && (!f.type || l.type === f.type) && (!f.status || l.status === f.status)

// D-260: chỉ cms.manage bật/tắt học thử; thiếu quyền thì ẩn ô và không gửi isFreeTrial.
function useTopicFields() {
  const canManage = useMyPermissions().data?.has('cms.manage')
  return canManage ? topicFields : topicFields.filter((f) => f.name !== 'isFreeTrial')
}

// Nút "Thêm ..." mở form tạo; lỗi 400/409 hiện trong form.
function AddBox({ label, fields, create }: { label: string; fields: FieldDef[]; create: (b: object) => Promise<unknown> }) {
  const [open, setOpen] = useState(false)
  if (!open)
    return (
      <div>
        <Button variant="ghost" icon={staffIcon.plus} onClick={() => setOpen(true)}>
          {label}
        </Button>
      </div>
    )
  const onSubmit = async (b: object) => {
    await create(b)
    setOpen(false)
  }
  return <NodeForm fields={fields} submitLabel={label} onSubmit={onSubmit} onCancel={() => setOpen(false)} />
}

function LessonLine({ l, topicId, onEdit }: { l: LessonView; topicId: number; onEdit: (lessonId: number) => void }) {
  const [showBanks, setShowBanks] = useState(false)
  const count = l.banks?.length ?? 0
  return (
    <NodeRow
      kind="lessons"
      id={l.id}
      depth="lesson"
      lead={<Icon src={LESSON_ICON[l.type] ?? staffIcon.typeTheory} size={16} className="text-ink-secondary" />}
      title={l.title}
      status={l.status}
      typeLabel={lessonTypeLabel(l.type)}
      exercises={count}
      menu={[
        { label: 'Sửa', icon: staffIcon.edit, onSelect: () => onEdit(l.id) },
        { label: showBanks ? 'Ẩn bài tập' : `Bài tập (${count})`, icon: staffIcon.exercises, onSelect: () => setShowBanks((v) => !v) },
      ]}
    >
      {showBanks && (
        <div className="py-2 pl-[64px] pr-3">
          <LessonBanksCard lesson={l} topicId={topicId} compact />
        </div>
      )}
    </NodeRow>
  )
}

function TopicBlock({ n, lessons, filtering, onEditLesson }: { n: TopicNode; lessons: LessonView[]; filtering: boolean; onEditLesson: (lessonId: number) => void }) {
  const t = n.topic
  const fields = useTopicFields()
  const canAuthor = useMyPermissions().data?.has('cms.content')
  const { courseId = '' } = useParams()
  const [layoutOpen, setLayoutOpen] = useState(false)
  const [openSet, setOpenSet] = useState<number | null>(null)
  const patch = useCmsWrite((b: object) => cmsWrites.patch('topics', t.id, b))
  const add = useCmsWrite((b: object) => cmsWrites.create(`topics/${t.id}`, 'lessons', b))
  const initial = { title: t.title, skill: t.skill ?? '', isFreeTrial: t.isFreeTrial }
  const sectioned = !filtering && (n.layout?.sections.length ?? 0) > 0
  const lessonLine = (l: LessonView) => <LessonLine key={l.id} l={l} topicId={t.id} onEdit={onEditLesson} />
  return (
    <>
    <NodeRow
      kind="topics"
      id={t.id}
      depth="topic"
      lead={
        <span className="inline-flex size-6 shrink-0 items-center justify-center rounded-[6px] bg-brand-soft text-brand-strong">
          <Icon src={SKILL_ICON[t.skill ?? ''] ?? staffIcon.typeSkills} size={16} />
        </span>
      }
      title={t.title}
      meta={[t.isFreeTrial ? 'Học thử' : null, `${n.lessons.length} bài`].filter(Boolean).join(' · ')}
      typeLabel={t.skill ? (skillLabel[t.skill as Skill] ?? t.skill) : undefined}
      status={t.status}
      menu={[{ label: 'Sắp xếp nội dung', icon: staffIcon.list, onSelect: () => setLayoutOpen(true) }]}
      editor={(close) => (
        <NodeForm
          fields={fields}
          initial={initial}
          submitLabel="Lưu chủ đề"
          onSubmit={async (b) => {
            // Ô trống không nằm trong body, nên gỡ kỹ năng phải nói rõ.
            await patch.mutateAsync(t.skill && !b.skill ? { ...b, clearSkill: true } : b)
            close()
          }}
          onCancel={close}
        />
      )}
    >
      {sectioned ? <TopicLayoutRows node={n} renderLesson={lessonLine} onOpenSet={setOpenSet} /> : lessons.map(lessonLine)}
      {canAuthor && (
        <div className="py-1 pl-[64px] pr-3">
          <AddBox label="Thêm bài giảng" fields={lessonFields} create={add.mutateAsync} />
        </div>
      )}
    </NodeRow>
    {openSet != null && <FlashcardSetDialog setId={openSet} lessons={n.lessons} onClose={() => setOpenSet(null)} />}
    {layoutOpen && <TopicLayoutDialog courseId={courseId} node={n} onClose={() => setLayoutOpen(false)} />}
    </>
  )
}

function LevelBlock({ n, topics, filtering, onEditLesson }: { n: LevelNode; topics: { n: TopicNode; lessons: LessonView[] }[]; filtering: boolean; onEditLesson: (lessonId: number) => void }) {
  const lv = n.level
  const newTopicFields = useTopicFields()
  const patch = useCmsWrite((b: object) => cmsWrites.patch('levels', lv.id, b))
  const canAuthor = useMyPermissions().data?.has('cms.content')
  const add = useCmsWrite((b: object) => cmsWrites.create(`levels/${lv.id}`, 'topics', b))
  return (
    <NodeRow
      kind="levels"
      id={lv.id}
      depth="level"
      lead={<span className="rounded-[6px] bg-brand-soft px-1.5 py-0.5 text-xs font-extrabold text-brand-strong">{lv.code}</span>}
      title={lv.title}
      meta={`${n.topics.length} chủ đề`}
      status={lv.status}
      editor={(close) => (
        <NodeForm
          fields={levelFields}
          initial={{ code: lv.code, title: lv.title }}
          submitLabel="Lưu cấp độ"
          onSubmit={async (b) => {
            await patch.mutateAsync(b)
            close()
          }}
          onCancel={close}
        />
      )}
    >
      {topics.map((t) => (
        <TopicBlock key={t.n.topic.id} n={t.n} lessons={t.lessons} filtering={filtering} onEditLesson={onEditLesson} />
      ))}
      {canAuthor && (
        <div className="py-1 pl-11 pr-3">
          <AddBox label="Thêm chủ đề" fields={newTopicFields} create={add.mutateAsync} />
        </div>
      )}
    </NodeRow>
  )
}

const HEADER = 'px-3 text-xs font-bold text-ink-secondary'

// FR-ADM-01: cây Level > Topic > bài học của một khóa (kể cả bản nháp).
export function CourseContentPage() {
  const canManage = useMyPermissions().data?.has('cms.manage')
  const { courseId = '' } = useParams()
  const [editingLessonId, setEditingLessonId] = useState<string | null>(null)
  const [filter, setFilter] = useState<Filter>({ q: '', type: '', status: '' })
  const [closed, setClosed] = useState<Set<string>>(new Set())
  const bank = useBankModal()
  const q = useCourseTree(courseId)
  const publish = useCmsWrite((p: boolean) => cmsWrites.setPublished('courses', Number(courseId), p))
  const addLevel = useCmsWrite((b: object) => cmsWrites.create(`courses/${Number(courseId)}`, 'levels', b))
  const filtering = !!(filter.q || filter.type || filter.status)
  const levels = q.data?.levels

  // Có lọc thì chỉ giữ chủ đề/cấp độ còn bài khớp; không lọc thì giữ nguyên cây.
  const view = useMemo(
    () =>
      (levels ?? [])
        .map((n) => ({
          n,
          topics: n.topics
            .map((t) => ({ n: t, lessons: t.lessons.filter((l) => matches(l, filter)) }))
            .filter((t) => !filtering || t.lessons.length > 0),
        }))
        .filter((l) => !filtering || l.topics.length > 0),
    [levels, filter, filtering],
  )

  if (q.isPending) return <Loading />
  // Đọc nền lỗi thì giữ cây đang có, không gỡ popup đang soạn dở
  if (!q.data) return <RetryError error={q.error} onRetry={() => q.refetch()} />
  const { course } = q.data
  const published = course.status === 'PUBLISHED'
  const topicCount = q.data.levels.reduce((s, l) => s + l.topics.length, 0)
  const lessonCount = q.data.levels.reduce((s, l) => s + l.topics.reduce((a, t) => a + t.lessons.length, 0), 0)
  const allKeys = q.data.levels.flatMap((l) => [`levels-${l.level.id}`, ...l.topics.map((t) => `topics-${t.topic.id}`)])
  const tree = {
    isOpen: (k: string) => !closed.has(k),
    toggle: (k: string) =>
      setClosed((s) => {
        const next = new Set(s)
        if (!next.delete(k)) next.add(k)
        return next
      }),
  }
  const set = (patch: Partial<Filter>) => setFilter((f) => ({ ...f, ...patch }))

  return (
    <div className="flex flex-col gap-4">
      <PageHeader
        breadcrumb={[{ label: 'Khóa học', to: COURSES }, { label: course.title }]}
        title={course.title}
        status={<StatusPill status={course.status} />}
        subtitle={`${q.data.levels.length} cấp độ · ${topicCount} chủ đề · ${lessonCount} bài`}
        actions={canManage && (
          <>
            <ButtonLink to={`${courseUrl(course.id)}/cau-hinh`} icon={staffIcon.settings}>
              Cấu hình
            </ButtonLink>
            <Button
              icon={published ? staffIcon.unpublish : undefined}
              aria-label={published ? 'Hủy xuất bản khóa' : 'Xuất bản khóa'}
              disabled={publish.isPending}
              onClick={() => publish.mutate(!published)}
            >
              {published ? 'Hủy xuất bản' : 'Xuất bản'}
            </Button>
          </>
        )}
      />
      {publish.isError && <WriteError error={publish.error} onRetry={() => publish.reset()} />}

      <div className="flex flex-wrap items-center gap-2">
        <SearchInput aria-label="Tìm bài giảng" placeholder="Tìm bài giảng" value={filter.q} onChange={(e) => set({ q: e.target.value })} className="w-full md:w-[260px]" />
        <Select aria-label="Loại bài" value={filter.type} onChange={(e) => set({ type: e.target.value })} className="w-full md:w-40">
          <option value="">Loại bài</option>
          {LESSON_TYPE_OPTIONS.map(([val, label]) => (
            <option key={val} value={val}>
              {label}
            </option>
          ))}
        </Select>
        <Select aria-label="Trạng thái" value={filter.status} onChange={(e) => set({ status: e.target.value })} className="w-full md:w-40">
          <option value="">Trạng thái</option>
          <option value="PUBLISHED">Xuất bản</option>
          <option value="DRAFT">Nháp</option>
        </Select>
        <Button variant="ghost" className="md:ml-auto" onClick={() => setClosed(closed.size === 0 ? new Set(allKeys) : new Set())}>
          {closed.size === 0 ? 'Thu gọn' : 'Mở rộng'}
        </Button>
      </div>

      <TreeOpen.Provider value={tree}>
        <div className="overflow-hidden rounded-[12px] border border-line bg-surface">
          <div className={`${GRID} hidden h-[34px] items-center border-b border-line md:grid`}>
            <span className={HEADER}>Nội dung</span>
            <span className={HEADER}>Loại</span>
            <span className={`${HEADER} text-right`}>Bài tập</span>
            <span className={HEADER}>Trạng thái</span>
            <span className="sr-only">Thao tác</span>
          </div>
          {q.data.levels.length === 0 && <p className="p-4 font-bold text-ink-secondary">Khóa học chưa có cấp độ nào.</p>}
          {q.data.levels.length > 0 && view.length === 0 && <p className="p-4 font-bold text-ink-secondary">Không có bài giảng phù hợp.</p>}
          {view.map((l) => (
            <LevelBlock key={l.n.level.id} n={l.n} topics={l.topics} filtering={filtering} onEditLesson={(id) => setEditingLessonId(String(id))} />
          ))}
        </div>
      </TreeOpen.Provider>
      {canManage && <AddBox label="Thêm cấp độ" fields={levelFields} create={addLevel.mutateAsync} />}

      {editingLessonId && <LessonEditModal tree={q.data} courseId={course.id} lessonId={editingLessonId} onClose={() => setEditingLessonId(null)} />}
      {bank.openId && <BankEditorModal bankId={bank.openId} onClose={bank.close} />}
    </div>
  )
}
