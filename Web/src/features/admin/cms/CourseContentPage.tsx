import { useState } from 'react'
import { Link, useParams } from 'react-router'
import { btnOutline, inputCls, Loading, PageHead, RetryError, Section, WriteError } from '../ui'
import { cmsWrites, LESSON_TYPE_OPTIONS, lessonTypeLabel, SKILLS, useCmsWrite, useCourseTree, type LessonView, type LevelNode, type TopicNode } from './api'
import { LessonBanksCard } from './LessonBanksCard'
import { LessonEditModal } from './LessonPages'
import { NodeForm, type FieldDef } from './NodeForm'
import { NodeRow, small } from './NodeRow'
import { COURSES, courseUrl, StatusPill } from './ui'

export const lessonFields: FieldDef[] = [
  { name: 'title', label: 'Tên bài giảng', required: true },
  { name: 'type', label: 'Loại bài', kind: 'select', options: LESSON_TYPE_OPTIONS, required: true },
  { name: 'videoRef', label: 'Video YouTube (mã hoặc URL)' },
]
const levelFields: FieldDef[] = [
  { name: 'code', label: 'Mã cấp độ', required: true },
  { name: 'title', label: 'Tên cấp độ', required: true },
]
const topicFields: FieldDef[] = [
  { name: 'title', label: 'Tên chủ đề', required: true },
  { name: 'skill', label: 'Kỹ năng', kind: 'select', options: SKILLS },
  { name: 'isFreeTrial', label: 'Học thử miễn phí', kind: 'check' },
]

// Nút "Thêm ..." mở form tạo; lỗi 400/409 hiện trong form.
function AddBox({ label, fields, create }: { label: string; fields: FieldDef[]; create: (b: object) => Promise<unknown> }) {
  const [open, setOpen] = useState(false)
  if (!open)
    return (
      <button type="button" onClick={() => setOpen(true)} className={`${btnOutline} !h-11 self-start`}>
        {label}
      </button>
    )
  const onSubmit = async (b: object) => {
    await create(b)
    setOpen(false)
  }
  return <NodeForm fields={fields} submitLabel={label} onSubmit={onSubmit} onCancel={() => setOpen(false)} />
}

const nest = 'ml-3 flex flex-col gap-2 border-l-2 border-line-brand pl-3'

function LessonLine({ l, topicId, onEdit }: { l: LessonView; topicId: number; onEdit: (lessonId: number) => void }) {
  const [showBanks, setShowBanks] = useState(false)
  const bankLabel = l.banks ? `Bài tập (${l.banks.length})` : 'Bài tập'
  return (
    <NodeRow
      kind="lessons"
      id={l.id}
      title={l.title}
      status={l.status}
      meta={[lessonTypeLabel(l.type), l.banks?.length ? `${l.banks.length} bộ bài tập` : null].filter(Boolean).join(' · ')}
      actions={
        <>
          <button type="button" onClick={() => setShowBanks((v) => !v)} aria-expanded={showBanks} className={small}>
            {bankLabel} {showBanks ? '▴' : '▾'}
          </button>
          <button type="button" onClick={() => onEdit(l.id)} className={small}>
            Chỉnh sửa
          </button>
        </>
      }
    >
      {showBanks && (
        <div className={nest}>
          <LessonBanksCard lesson={l} topicId={topicId} compact />
        </div>
      )}
    </NodeRow>
  )
}

function TopicBlock({ n, lessonFilter, onEditLesson }: { n: TopicNode; lessonFilter: string; onEditLesson: (lessonId: number) => void }) {
  const t = n.topic
  const patch = useCmsWrite((b: object) => cmsWrites.patch('topics', t.id, b))
  const add = useCmsWrite((b: object) => cmsWrites.create(`topics/${t.id}`, 'lessons', b))
  const initial = { title: t.title, skill: t.skill ?? '', isFreeTrial: t.isFreeTrial }
  const visibleLessons = lessonFilter ? n.lessons.filter((l) => l.type === lessonFilter) : n.lessons
  return (
    <NodeRow
      kind="topics"
      id={t.id}
      title={t.title}
      status={t.status}
      meta={[t.skill, t.isFreeTrial ? 'Học thử' : null].filter(Boolean).join(' · ') || undefined}
      editor={(close) => (
        <NodeForm
          fields={topicFields}
          initial={initial}
          submitLabel="Lưu chủ đề"
          onSubmit={async (b) => {
            await patch.mutateAsync(b)
            close()
          }}
          onCancel={close}
        />
      )}
    >
      <div className={nest}>
        {visibleLessons.map((l) => (
          <LessonLine key={l.id} l={l} topicId={t.id} onEdit={onEditLesson} />
        ))}
        {lessonFilter && n.lessons.length > 0 && visibleLessons.length === 0 && (
          <p className="text-xs font-semibold text-ink-secondary">Không có bài giảng loại {lessonTypeLabel(lessonFilter)} trong chủ đề này.</p>
        )}
        <AddBox label="Thêm bài giảng" fields={lessonFields} create={add.mutateAsync} />
      </div>
    </NodeRow>
  )
}

function LevelBlock({ n, lessonFilter, onEditLesson }: { n: LevelNode; lessonFilter: string; onEditLesson: (lessonId: number) => void }) {
  const lv = n.level
  const patch = useCmsWrite((b: object) => cmsWrites.patch('levels', lv.id, b))
  const add = useCmsWrite((b: object) => cmsWrites.create(`levels/${lv.id}`, 'topics', b))
  return (
    <NodeRow
      kind="levels"
      id={lv.id}
      title={`${lv.code} · ${lv.title}`}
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
      <div className={nest}>
        {n.topics.map((t) => (
          <TopicBlock key={t.topic.id} n={t} lessonFilter={lessonFilter} onEditLesson={onEditLesson} />
        ))}
        <AddBox label="Thêm chủ đề" fields={topicFields} create={add.mutateAsync} />
      </div>
    </NodeRow>
  )
}

// FR-ADM-01: cây Level > Topic > bài học của một khóa (kể cả bản nháp).
export function CourseContentPage() {
  const { courseId = '' } = useParams()
  const [editingLessonId, setEditingLessonId] = useState<string | null>(null)
  const [lessonFilter, setLessonFilter] = useState('')
  const q = useCourseTree(courseId)
  const publish = useCmsWrite((p: boolean) => cmsWrites.setPublished('courses', Number(courseId), p))
  const addLevel = useCmsWrite((b: object) => cmsWrites.create(`courses/${Number(courseId)}`, 'levels', b))
  if (q.isPending) return <Loading />
  if (q.isError) return <RetryError error={q.error} onRetry={() => q.refetch()} />
  const { course, levels } = q.data
  const published = course.status === 'PUBLISHED'
  return (
    <div className="flex flex-col gap-4">
      <PageHead title={course.title} sub="Nội dung khóa học" />
      <div className="flex flex-wrap items-center gap-2">
        <StatusPill status={course.status} />
        <button type="button" className={small} disabled={publish.isPending} onClick={() => publish.mutate(!published)}>
          {published ? 'Hủy xuất bản khóa' : 'Xuất bản khóa'}
        </button>
        <Link to={`${courseUrl(course.id)}/cau-hinh`} className={small}>
          Cấu hình học và kiểm tra
        </Link>
      </div>
      {publish.isError && <WriteError error={publish.error} onRetry={() => publish.reset()} />}
      <Section title="Cấp độ, chủ đề và bài giảng">
        {levels.length > 0 && (
          <div className="flex flex-wrap items-center gap-2">
            <label htmlFor="lesson-type-filter" className="text-xs font-extrabold text-ink-secondary">
              Lọc loại bài giảng
            </label>
            <select
              id="lesson-type-filter"
              value={lessonFilter}
              onChange={(e) => setLessonFilter(e.target.value)}
              className={`${inputCls} !min-h-[40px] !w-auto !py-1.5 text-sm`}
            >
              <option value="">Tất cả loại bài giảng</option>
              {LESSON_TYPE_OPTIONS.map(([val, label]) => (
                <option key={val} value={val}>
                  {label}
                </option>
              ))}
            </select>
          </div>
        )}
        {levels.length === 0 && <p className="font-bold text-ink-secondary">Khóa học chưa có cấp độ nào.</p>}
        {levels.map((n) => (
          <LevelBlock key={n.level.id} n={n} lessonFilter={lessonFilter} onEditLesson={(id) => setEditingLessonId(String(id))} />
        ))}
        <AddBox label="Thêm cấp độ" fields={levelFields} create={addLevel.mutateAsync} />
      </Section>
      <Link to={COURSES} className={`${small} self-start`}>
        Về danh sách khóa
      </Link>
      {editingLessonId && (
        <LessonEditModal
          tree={q.data}
          courseId={course.id}
          lessonId={editingLessonId}
          onClose={() => setEditingLessonId(null)}
        />
      )}
    </div>
  )
}
