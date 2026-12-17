import { Button, ButtonLink, DataTable, PageHeader, staffIcon, Status } from '../../../components/staff'
import { useState } from 'react'
import { Loading, RetryError, WriteError } from '../ui'
import { cmsWrites, useCmsWrite, useCourses, type CourseView } from './api'
import { CourseEditDialog } from './CourseEditDialog'
import { DeleteConfirm } from './DeleteConfirm'
import { CMS, courseUrl, StatusPill } from './ui'

// FR-ADM-01: danh sách khóa học (cả bản nháp), mỗi khóa một dòng, bấm vào mở cây nội dung.
export function CoursesPage() {
  const q = useCourses()
  const courses = q.data?.pages.flatMap((p) => p.data) ?? []
  const [deleting, setDeleting] = useState<CourseView | null>(null)
  const [editing, setEditing] = useState<CourseView | null>(null)
  const [saved, setSaved] = useState('')
  const remove = useCmsWrite((c: CourseView) => cmsWrites.remove('courses', c.id))
  return (
    <div className="flex flex-col gap-4">
      <PageHeader
        title="Khóa học"
        status={<span role="status">{saved && <Status tone="success">Đã lưu khóa “{saved}”.</Status>}</span>}
        subtitle={q.isSuccess ? `${courses.length}${q.hasNextPage ? '+' : ''} khóa` : 'Soạn và xuất bản nội dung học tập.'}
        actions={
          <ButtonLink to={`${CMS}/khoa-hoc/moi`} variant="primary" icon={staffIcon.plus}>
            Tạo khóa học
          </ButtonLink>
        }
      />
      {q.isPending && <Loading />}
      {q.isError && <RetryError error={q.error} onRetry={() => q.refetch()} />}
      {remove.isError && <WriteError error={remove.error} />}
      {deleting && (
        <DeleteConfirm kind="courses" id={deleting.id} title={`khóa "${deleting.title}"`} published={deleting.status === 'PUBLISHED'} pending={remove.isPending} className="rounded-[8px] px-3 py-2"
          onConfirm={() => { remove.mutate(deleting); setDeleting(null) }} onCancel={() => setDeleting(null)} />
      )}
      {q.isSuccess && courses.length === 0 && <p className="font-bold text-ink-secondary">Chưa có khóa học nào.</p>}
      {courses.length > 0 && (
        <DataTable
          caption="Danh sách khóa học"
          rows={courses}
          rowKey={(c) => c.id}
          rowHref={(c) => courseUrl(c.id)}
          rowMenuLabel={(c) => `Thao tác khóa ${c.title}`}
          rowMenu={(c) => [
            {
              label: 'Sửa thông tin',
              icon: staffIcon.edit,
              onSelect: () => {
                setSaved('')
                setEditing(c)
              },
            },
            { label: 'Xóa', icon: staffIcon.delete, danger: true, disabled: remove.isPending, onSelect: () => !remove.isPending && setDeleting(c) },
          ]}
          columns={[
            { key: 'title', header: 'Khóa học', render: (c) => c.title },
            { key: 'desc', header: 'Mô tả', render: (c) => <span className="text-ink-secondary">{c.description || c.slug}</span> },
            { key: 'status', header: 'Trạng thái', width: 'w-32', render: (c) => <StatusPill status={c.status} /> },
          ]}
        />
      )}
      {editing && (
        <CourseEditDialog
          course={editing}
          onClose={() => setEditing(null)}
          onSaved={(title) => {
            setSaved(title)
            setEditing(null)
          }}
        />
      )}
      {q.hasNextPage && (
        <Button className="self-start" disabled={q.isFetchingNextPage} onClick={() => q.fetchNextPage()}>
          {q.isFetchingNextPage ? 'Đang tải...' : 'Tải thêm'}
        </Button>
      )}
    </div>
  )
}
