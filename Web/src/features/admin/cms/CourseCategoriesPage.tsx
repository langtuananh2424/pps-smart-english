import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { applyApiError } from '../../../auth/formErrors'
import { Button, DataTable, PageHeader, Status, staffIcon } from '../../../components/staff'
import { ApiError } from '../../../lib/api'
import { AdminDialog, confirmDiscard } from '../AdminDialog'
import { FieldText, Loading, RetryError, WriteError } from '../ui'
import { cmsWrites, useCmsWrite, useCourseCategories, type CourseCategory } from './api'
import { COURSES, writeMessage } from './ui'

const schema = z.object({
  name: z.string().trim().min(1, 'Vui lòng nhập tên danh mục').max(60, 'Tên tối đa 60 ký tự'),
  sortOrder: z
    .string()
    .trim()
    .regex(/^\d*$/, 'Thứ tự là số nguyên')
    .refine((v) => v === '' || Number(v) <= 10000, 'Thứ tự từ 0 đến 10000'),
})
type Values = z.infer<typeof schema>

// Tạo hoặc sửa một danh mục. Thứ tự nhỏ đứng trước ở bộ lọc trang Khóa học của học viên.
function CategoryDialog({ category, onClose, onSaved }: { category: CourseCategory | null; onClose: () => void; onSaved: (name: string) => void }) {
  const [msg, setMsg] = useState('')
  const write = useCmsWrite((b: { name?: string; sortOrder?: number }) =>
    category ? cmsWrites.patchCategory(category.id, b) : cmsWrites.createCategory(b as { name: string }),
  )
  const form = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: { name: category?.name ?? '', sortOrder: category ? String(category.sortOrder) : '' },
  })
  const { errors, isDirty, isSubmitting } = form.formState
  const close = () => confirmDiscard(isDirty) && onClose()
  const submit = form.handleSubmit(async (v) => {
    setMsg('')
    try {
      await write.mutateAsync({ name: v.name, ...(v.sortOrder === '' ? {} : { sortOrder: Number(v.sortOrder) }) })
      onSaved(v.name)
    } catch (e) {
      const own = e instanceof ApiError && e.status < 500 && e.status !== 401 && e.status !== 403
      setMsg(own ? applyApiError(e, form.setError, ['name', 'sortOrder']) : writeMessage(e))
    }
  })
  return (
    <AdminDialog title={category ? 'Sửa danh mục' : 'Tạo danh mục'} subtitle={category?.name} busy={isSubmitting} onClose={close}>
      <form onSubmit={submit} noValidate className="flex flex-col gap-3">
        <FieldText id="name" label="Tên danh mục *" reg={form.register('name')} error={errors.name} placeholder="Ví dụ: Theo kỹ năng" />
        <FieldText
          id="sortOrder"
          label="Thứ tự hiển thị"
          reg={form.register('sortOrder')}
          error={errors.sortOrder}
          placeholder={category ? undefined : 'Để trống để xếp cuối'}
          hint="Số nhỏ đứng trước. Khóa mới không chọn danh mục sẽ vào danh mục đứng đầu."
        />
        {msg && (
          <p role="alert" className="font-bold text-danger-fg">
            {msg}
          </p>
        )}
        <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <Button disabled={isSubmitting} onClick={close}>
            Hủy
          </Button>
          <Button type="submit" variant="primary" disabled={isSubmitting || (!!category && !isDirty)}>
            Lưu
          </Button>
        </div>
      </form>
    </AdminDialog>
  )
}

// D-228, FR-ADM-01: danh mục khóa (Toàn diện, Theo kỹ năng, Bổ trợ...), độc lập với chương trình và loại khóa.
export function CourseCategoriesPage() {
  const q = useCourseCategories()
  const [editing, setEditing] = useState<CourseCategory | 'new' | null>(null)
  const [saved, setSaved] = useState('')
  const remove = useCmsWrite((c: CourseCategory) => cmsWrites.removeCategory(c.id))
  const rows = q.data ?? []
  return (
    <div className="flex flex-col gap-4">
      <PageHeader
        breadcrumb={[{ label: 'Khóa học', to: COURSES }, { label: 'Danh mục khóa' }]}
        title="Danh mục khóa"
        status={<span role="status">{saved && <Status tone="success">{saved}</Status>}</span>}
        subtitle="Học viên lọc khóa theo danh mục ở trang Khóa học. Danh mục còn khóa thì không xóa được."
        actions={
          <Button
            variant="primary"
            icon={staffIcon.plus}
            onClick={() => {
              setSaved('')
              setEditing('new')
            }}
          >
            Tạo danh mục
          </Button>
        }
      />
      {q.isPending && <Loading />}
      {q.isError && <RetryError error={q.error} onRetry={() => q.refetch()} />}
      {remove.isError && <WriteError error={remove.error} />}
      {q.isSuccess && rows.length === 0 && <p className="font-bold text-ink-secondary">Chưa có danh mục nào. Hãy tạo trước khi tạo khóa học.</p>}
      {rows.length > 0 && (
        <DataTable
          caption="Danh sách danh mục khóa"
          rows={rows}
          rowKey={(c) => c.id}
          rowMenuLabel={(c) => `Thao tác danh mục ${c.name}`}
          rowMenu={(c) => [
            {
              label: 'Sửa',
              icon: staffIcon.edit,
              onSelect: () => {
                setSaved('')
                setEditing(c)
              },
            },
            {
              label: c.courseCount > 0 ? `Xóa (còn ${c.courseCount} khóa)` : 'Xóa',
              icon: staffIcon.delete,
              danger: true,
              disabled: remove.isPending || c.courseCount > 0,
              onSelect: () => {
                if (c.courseCount > 0 || remove.isPending || !window.confirm(`Xóa danh mục "${c.name}"?`)) return
                setSaved('')
                remove.mutate(c, { onSuccess: () => setSaved(`Đã xóa danh mục “${c.name}”.`) })
              },
            },
          ]}
          columns={[
            { key: 'name', header: 'Danh mục', render: (c) => c.name },
            { key: 'order', header: 'Thứ tự', width: 'w-24', numeric: true, render: (c) => c.sortOrder },
            { key: 'count', header: 'Số khóa', width: 'w-28', numeric: true, render: (c) => c.courseCount },
          ]}
        />
      )}
      {editing && (
        <CategoryDialog
          category={editing === 'new' ? null : editing}
          onClose={() => setEditing(null)}
          onSaved={(name) => {
            setSaved(`Đã lưu danh mục “${name}”.`)
            setEditing(null)
          }}
        />
      )}
    </div>
  )
}
