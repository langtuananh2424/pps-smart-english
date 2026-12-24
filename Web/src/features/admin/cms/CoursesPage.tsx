import { ButtonLink, DataTable, FilterBar, PageHeader, Pager, SearchInput, staffIcon, Status, useListParams } from '../../../components/staff'
import { useState } from 'react'
import { Loading, RetryError, WriteError } from '../ui'
import { useMyPermissions } from '../api'
import { cmsWrites, useCmsWrite, useCourses, type CourseView } from './api'
import { CourseEditDialog } from './CourseEditDialog'
import { DeleteConfirm } from './DeleteConfirm'
import { CMS, courseUrl, StatusPill } from './ui'

// FR-ADM-01: danh sách khóa học (cả bản nháp), mỗi khóa một dòng, bấm vào mở cây nội dung.
export function CoursesPage() {
  const canManage = useMyPermissions().data?.has('cms.manage')
  const f = useListParams({ q: '' })
  const q = useCourses(f.params.q, f.page)
  const courses = q.data?.data ?? []
  const [deleting, setDeleting] = useState<CourseView | null>(null)
  const [editing, setEditing] = useState<CourseView | null>(null)
  const [saved, setSaved] = useState('')
  const remove = useCmsWrite((c: CourseView) => cmsWrites.remove('courses', c.id))
  return (
    <div className="flex flex-col gap-4">
      <PageHeader
        title="Khóa học"
        status={<span role="status">{saved && <Status tone="success">Đã lưu khóa “{saved}”.</Status>}</span>}
        subtitle={q.isSuccess ? `${q.data.total ?? courses.length} khóa` : 'Soạn và xuất bản nội dung học tập.'}
        actions={canManage && (
          <>
            <ButtonLink to={`${CMS}/danh-muc-khoa`} icon={staffIcon.list}>
              Danh mục khóa
            </ButtonLink>
            <ButtonLink to={`${CMS}/khoa-hoc/moi`} variant="primary" icon={staffIcon.plus}>
              Tạo khóa học
            </ButtonLink>
          </>
        )}
      />
      <FilterBar>
        <SearchInput aria-label="Tìm theo tên khóa học" placeholder="Tìm theo tên khóa học" value={f.text} onChange={(e) => f.setText(e.target.value)} className="w-full sm:w-[280px]" />
      </FilterBar>
      {q.isPending && <Loading />}
      {q.isError && <RetryError error={q.error} onRetry={() => q.refetch()} />}
      {remove.isError && <WriteError error={remove.error} />}
      {deleting && (
        <DeleteConfirm kind="courses" id={deleting.id} title={`khóa "${deleting.title}"`} published={deleting.status === 'PUBLISHED'} pending={remove.isPending} className="rounded-[8px] px-3 py-2"
          onConfirm={() => { remove.mutate(deleting); setDeleting(null) }} onCancel={() => setDeleting(null)} />
      )}
      {q.isSuccess && courses.length === 0 && <p className="font-bold text-ink-secondary">{f.params.q ? 'Không tìm thấy khóa học nào.' : 'Chưa có khóa học nào.'}</p>}
      {courses.length > 0 && (
        <DataTable
          caption="Danh sách khóa học"
          rows={courses}
          rowKey={(c) => c.id}
          rowHref={(c) => courseUrl(c.id)}
          rowMenuLabel={(c) => `Thao tác khóa ${c.title}`}
          rowMenu={canManage ? (c) => [
            {
              label: 'Sửa thông tin',
              icon: staffIcon.edit,
              onSelect: () => {
                setSaved('')
                setEditing(c)
              },
            },
            { label: 'Xóa', icon: staffIcon.delete, danger: true, disabled: remove.isPending, onSelect: () => !remove.isPending && setDeleting(c) },
          ] : undefined}
          columns={[
            { key: 'title', header: 'Khóa học', render: (c) => c.title },
            { key: 'desc', header: 'Mô tả', render: (c) => <span className="text-ink-secondary">{c.description || c.slug}</span> },
            { key: 'category', header: 'Danh mục', width: 'w-40', render: (c) => c.categoryName ?? '—' },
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
      <Pager page={f.page} total={q.data?.total} busy={q.isPlaceholderData} onPage={f.setPage} />
    </div>
  )
}
