import { useCallback, useEffect, useRef } from 'react'
import { useLocation, useNavigate, useParams } from 'react-router'
import { Button, ButtonLink, Card, PageHeader, staffIcon } from '../../../components/staff'
import { confirmDiscard } from '../AdminDialog'
import { Loading, RetryError, WriteError } from '../ui'
import { GlossaryCard } from './GlossaryCard'
import { LessonBanksCard } from './LessonBanksCard'
import { LessonVideoCard } from './LessonVideoCard'
import { cmsWrites, LESSON_TYPE_HINT, LESSON_TYPE_OPTIONS, lessonTypeLabel, useCmsWrite, useCourseTree, type CourseTree, type LessonView } from './api'
import { NodeForm, type FieldDef } from './NodeForm'
import { PresentationField } from './steps/PresentationField'
import { StepsCard } from './steps/StepsCard'
import { BankEditorModal, useBankModal } from './questions/BankEditorModal'
import { DirtyContext } from './questions/dirty'
import { COURSES, courseUrl, StatusPill } from './ui'

const infoFields: FieldDef[] = [
  { name: 'title', label: 'Tiêu đề', required: true },
  { name: 'type', label: 'Loại bài', kind: 'select', options: LESSON_TYPE_OPTIONS, required: true, half: true, hint: LESSON_TYPE_HINT },
  { name: 'durationSec', label: 'Thời lượng (giây)', kind: 'number', half: true },
]

const stepInfoFields: FieldDef[] = [
  ...infoFields.slice(0, 2),
  { name: 'estimatedMinutes', label: 'Số phút dự kiến', kind: 'number', half: true },
  { name: 'learningObjective', label: 'Mục tiêu bài' },
]

// Tìm bài giảng trong cây kèm topicId và tên chủ đề cho breadcrumb.
function locate(tree: CourseTree, lessonId: string) {
  for (const lv of tree.levels)
    for (const t of lv.topics) {
      const lesson = t.lessons.find((l) => String(l.id) === lessonId)
      if (lesson) return { lesson, topicId: t.topic.id, topicTitle: t.topic.title }
    }
  return null
}

// 120 giây -> "2 phút"; dưới một phút ghi giây.
const fmtDuration = (sec: number) => (sec >= 60 ? `${Math.round(sec / 60)} phút` : `${sec} giây`)

const notFound = <p role="alert" className="font-bold text-ink-secondary">Không tìm thấy bài giảng.</p>

export function LessonEditorPanel({
  tree,
  courseId,
  lessonId,
  onClose,
}: {
  tree: CourseTree
  courseId: string | number
  lessonId: string
  onClose?: () => void
}) {
  const navigate = useNavigate()
  const patch = useCmsWrite((b: object) => cmsWrites.patch('lessons', Number(lessonId), b))
  const publish = useCmsWrite((p: boolean) => cmsWrites.setPublished('lessons', Number(lessonId), p))
  const found = locate(tree, lessonId)
  if (!found) return notFound
  const lesson: LessonView = found.lesson
  const published = lesson.status === 'PUBLISHED'
  const toggle = async () => {
    await publish.mutateAsync(!published).then(
      () => {
        if (!published && !onClose) {
          navigate(`${courseUrl(courseId)}/bai-giang/${lessonId}/da-xuat-ban`, { state: { published: true } })
        }
      },
      () => undefined,
    )
  }

  const count = lesson.banks?.length ?? 0
  const steps = lesson.presentation === 'STEPS'
  const subtitle = [lessonTypeLabel(lesson.type), steps ? 'Theo bước' : lesson.durationSec != null ? fmtDuration(lesson.durationSec) : null, `${count} bài tập`].filter(Boolean).join(' · ')
  // Trong popup, breadcrumb chỉ là chữ để không rời màn đang mở.
  const crumbs = onClose
    ? [{ label: 'Khóa học' }, { label: tree.course.title }, { label: found.topicTitle }]
    : [{ label: 'Khóa học', to: COURSES }, { label: tree.course.title, to: courseUrl(courseId) }, { label: found.topicTitle }]

  const header = (
    <PageHeader
      breadcrumb={crumbs}
      title={lesson.title}
      status={<StatusPill status={lesson.status} />}
      subtitle={subtitle}
      actions={
        <>
          <Button
            variant="primary"
            icon={published ? staffIcon.unpublish : undefined}
            aria-label={published ? 'Hủy xuất bản bài giảng' : 'Xuất bản bài giảng'}
            disabled={publish.isPending}
            onClick={toggle}
          >
            {published ? 'Hủy xuất bản' : 'Xuất bản'}
          </Button>
          {onClose && (
            <Button aria-label="Đóng popup chỉnh sửa bài giảng" onClick={onClose}>
              Đóng
            </Button>
          )}
        </>
      }
    />
  )

  return (
    <div className="flex flex-col gap-4">
      {onClose ? <div className="sticky top-0 z-10 -mx-4 -mt-4 border-b border-line bg-surface px-4 py-3 md:-mx-6 md:-mt-6 md:px-6">{header}</div> : header}

      {publish.isError && <WriteError error={publish.error} onRetry={() => publish.reset()} />}

      <PresentationField lesson={lesson} />

      <div className="grid gap-4 lg:grid-cols-2 lg:items-start">
        <Card title="Nội dung">
          <NodeForm
            key={`i${lesson.id}${steps}`}
            fields={steps ? stepInfoFields : infoFields}
            initial={steps
              ? { title: lesson.title, type: lesson.type, estimatedMinutes: String(lesson.estimatedMinutes ?? ''), learningObjective: lesson.learningObjective ?? '' }
              : { title: lesson.title, type: lesson.type, durationSec: lesson.durationSec == null ? '' : String(lesson.durationSec) }}
            submitLabel="Lưu bài giảng"
            onSubmit={(b) => patch.mutateAsync(b)}
          />
        </Card>
        {steps ? (
          <div className="min-w-0 lg:col-span-2">
            <StepsCard key={lesson.id} lesson={lesson} />
          </div>
        ) : <LessonVideoCard lesson={lesson} />}
        <div className="lg:col-span-2">
          <LessonBanksCard lesson={lesson} topicId={found.topicId} />
        </div>
        {!steps && (
          <div className="lg:col-span-2">
            <GlossaryCard lessonId={lesson.id} />
          </div>
        )}
      </div>
    </div>
  )
}

export function LessonEditModal({
  tree,
  courseId,
  lessonId,
  onClose,
}: {
  tree: CourseTree
  courseId: string | number
  lessonId: string
  onClose: () => void
}) {
  // Các bước chưa lưu thì hỏi trước khi đóng.
  const dirty = useRef(false)
  const report = useCallback((_: string, isDirty: boolean) => { dirty.current = isDirty }, [])
  const close = useCallback(() => confirmDiscard(dirty.current) && onClose(), [onClose])
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') close()
    }
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [close])

  return (
    <div
      onMouseDown={(e) => {
        if (e.target === e.currentTarget) close()
      }}
      className="fixed inset-0 z-50 flex items-center justify-center bg-ink/50 p-2 backdrop-blur-[2px] md:p-5"
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-label="Chỉnh sửa bài giảng"
        className="max-h-[92dvh] w-full max-w-[96vw] overflow-y-auto rounded-[12px] border border-line bg-surface p-4 shadow-2xl md:p-6 xl:max-w-7xl"
      >
        <DirtyContext.Provider value={report}>
          <LessonEditorPanel tree={tree} courseId={courseId} lessonId={lessonId} onClose={close} />
        </DirtyContext.Provider>
      </div>
    </div>
  )
}

// FR-ADM-01: chỉnh sửa bài giảng (Figma 369:8154). Các thẻ gửi PATCH một phần; thẻ video có tải lên và phụ đề (D-171, D-172), thẻ glossary là D-173.
export function LessonEditPage() {
  const { courseId = '', lessonId = '' } = useParams()
  const bank = useBankModal()
  const q = useCourseTree(courseId)
  if (q.isPending) return <Loading />
  if (q.isError) return <RetryError error={q.error} onRetry={() => q.refetch()} />
  return (
    <>
      <LessonEditorPanel tree={q.data} courseId={courseId} lessonId={lessonId} />
      {bank.openId && <BankEditorModal bankId={bank.openId} onClose={bank.close} />}
    </>
  )
}

// Kết quả sau khi xuất bản (Figma 370:7578).
export function PublishedLessonPage() {
  const { courseId = '', lessonId = '' } = useParams()
  const justPublished = (useLocation().state as { published?: boolean } | null)?.published === true
  const q = useCourseTree(courseId)
  if (q.isPending) return <Loading />
  if (q.isError) return <RetryError error={q.error} onRetry={() => q.refetch()} />
  const found = locate(q.data, lessonId)
  if (!found) return notFound
  // Gõ thẳng URL của bài còn nháp: không báo "đã xuất bản" sai. Cờ state chỉ có khi vừa xuất bản xong (cây có thể chưa kịp tải lại).
  if (found.lesson.status !== 'PUBLISHED' && !justPublished)
    return (
      <div className="flex flex-col gap-3">
        <p role="alert" className="font-bold text-ink-secondary">{found.lesson.title} chưa được xuất bản.</p>
        <ButtonLink to={`${courseUrl(courseId)}/bai-giang/${lessonId}`} className="self-start">
          Về màn chỉnh sửa
        </ButtonLink>
      </div>
    )
  return (
    <div className="flex flex-col gap-4">
      <PageHeader
        breadcrumb={[{ label: 'Khóa học', to: COURSES }, { label: q.data.course.title, to: courseUrl(courseId) }, { label: found.topicTitle }]}
        title="Đã xuất bản bài giảng"
        actions={
          <ButtonLink to={courseUrl(courseId)} variant="primary">
            Về nội dung khóa
          </ButtonLink>
        }
      />
      <Card>
        <p role="status" className="break-words text-[14px] font-bold text-ink">
          {found.lesson.title}
        </p>
      </Card>
    </div>
  )
}
