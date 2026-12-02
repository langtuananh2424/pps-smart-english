import { useEffect } from 'react'
import { Link, useLocation, useNavigate, useParams } from 'react-router'
import { btnOutline, Loading, PageHead, RetryError, Section, WriteError } from '../ui'
import { GlossaryCard } from './GlossaryCard'
import { LessonBanksCard } from './LessonBanksCard'
import { LessonVideoCard } from './LessonVideoCard'
import { cmsWrites, LESSON_TYPE_OPTIONS, useCmsWrite, useCourseTree, type CourseTree, type LessonView } from './api'
import { NodeForm, type FieldDef } from './NodeForm'
import { small } from './NodeRow'
import { courseUrl, pillPrimary, StatusPill } from './ui'

const infoFields: FieldDef[] = [
  { name: 'title', label: 'Tiêu đề', required: true },
  { name: 'type', label: 'Loại bài', kind: 'select', options: LESSON_TYPE_OPTIONS, required: true, half: true },
  { name: 'durationSec', label: 'Thời lượng (giây)', kind: 'number', half: true },
]

// Tìm bài giảng trong cây kèm topicId và đường dẫn "Khóa / Cấp độ / Chủ đề" cho dòng phụ đề.
function locate(tree: CourseTree, lessonId: string) {
  for (const lv of tree.levels)
    for (const t of lv.topics) {
      const lesson = t.lessons.find((l) => String(l.id) === lessonId)
      if (lesson) return { lesson, topicId: t.topic.id, path: [tree.course.title, lv.level.title, t.topic.title].join(' / ') }
    }
  return null
}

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

  const publishBtn = (
    <button type="button" className={`${pillPrimary} !h-10 px-4 text-sm`} disabled={publish.isPending} onClick={toggle}>
      {published ? 'Hủy xuất bản bài giảng' : 'Xuất bản bài giảng'}
    </button>
  )

  return (
    <div className="flex flex-col gap-4">
      {onClose ? (
        <header className="sticky top-0 z-10 -mx-4 -mt-4 flex flex-wrap items-center justify-between gap-3 border-b border-line bg-surface px-4 py-3 md:-mx-6 md:-mt-6 md:px-6 md:py-4">
          <div className="flex min-w-0 flex-col gap-1">
            <p className="text-sm font-semibold text-brand-strong">{found.path}</p>
            <div className="flex flex-wrap items-center gap-2">
              <h2 className="text-xl font-black text-ink lg:text-2xl">Chỉnh sửa bài giảng</h2>
              <StatusPill status={lesson.status} />
            </div>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            {publishBtn}
            <button type="button" onClick={onClose} className={`${btnOutline} !h-10 shrink-0 px-3.5 text-sm`} aria-label="Đóng popup chỉnh sửa bài giảng">
              Đóng ✕
            </button>
          </div>
        </header>
      ) : (
        <div className="flex flex-wrap items-end justify-between gap-3">
          <PageHead title="Chỉnh sửa bài giảng" sub={found.path} />
          <div className="flex flex-wrap items-center gap-2">
            <StatusPill status={lesson.status} />
            {publishBtn}
          </div>
        </div>
      )}

      {publish.isError && <WriteError error={publish.error} onRetry={() => publish.reset()} />}

      <div className="grid gap-4 lg:grid-cols-2 lg:items-stretch">
        <Section title="Nội dung bài giảng">
          <NodeForm
            key={`i${lesson.id}`}
            fields={infoFields}
            initial={{ title: lesson.title, type: lesson.type, durationSec: lesson.durationSec == null ? '' : String(lesson.durationSec) }}
            submitLabel="Lưu bài giảng"
            onSubmit={(b) => patch.mutateAsync(b)}
          />
        </Section>
        <LessonVideoCard lesson={lesson} />
        <div className="lg:col-span-2">
          <LessonBanksCard lesson={lesson} topicId={found.topicId} />
        </div>
        <div className="lg:col-span-2">
          <GlossaryCard lessonId={lesson.id} />
        </div>
      </div>

      {!onClose && (
        <Link to={courseUrl(courseId)} className={`${small} self-start`}>
          Về nội dung khóa
        </Link>
      )}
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
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose()
    }
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [onClose])

  return (
    <div
      onMouseDown={(e) => {
        if (e.target === e.currentTarget) onClose()
      }}
      className="fixed inset-0 z-50 flex items-center justify-center bg-ink/50 p-2 backdrop-blur-[2px] md:p-5"
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-label="Chỉnh sửa bài giảng"
        className="max-h-[92dvh] w-full max-w-[96vw] overflow-y-auto rounded-xl border border-line bg-surface p-4 shadow-2xl md:p-6 xl:max-w-7xl"
      >
        <LessonEditorPanel tree={tree} courseId={courseId} lessonId={lessonId} onClose={onClose} />
      </div>
    </div>
  )
}

// FR-ADM-01: chỉnh sửa bài giảng (Figma 369:8154). Các thẻ gửi PATCH một phần; thẻ video có tải lên và phụ đề (D-171, D-172), thẻ glossary là D-173.
export function LessonEditPage() {
  const { courseId = '', lessonId = '' } = useParams()
  const q = useCourseTree(courseId)
  if (q.isPending) return <Loading />
  if (q.isError) return <RetryError error={q.error} onRetry={() => q.refetch()} />
  return <LessonEditorPanel tree={q.data} courseId={courseId} lessonId={lessonId} />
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
        <Link to={`${courseUrl(courseId)}/bai-giang/${lessonId}`} className={`${small} self-start`}>
          Về màn chỉnh sửa
        </Link>
      </div>
    )
  return (
    <div className="flex flex-col gap-4">
      <PageHead title="Đã xuất bản bài giảng" />
      <section role="status" className="flex flex-col gap-3 rounded-[18px] border border-line-brand bg-success-bg p-5">
        <p className="break-words text-lg font-extrabold text-success-fg">{found.lesson.title}</p>
        <Link to={courseUrl(courseId)} className={`${pillPrimary} self-start`}>
          Về nội dung khóa
        </Link>
      </section>
    </div>
  )
}
