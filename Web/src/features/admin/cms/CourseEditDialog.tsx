import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { applyApiError } from '../../../auth/formErrors'
import { Button } from '../../../components/staff'
import { ApiError } from '../../../lib/api'
import { AdminDialog, confirmDiscard } from '../AdminDialog'
import { cmsWrites, useCmsWrite, type CourseView } from './api'
import { CourseDetailFields, courseInfoSchema, CourseTitleField, type CourseInfo } from './courseFields'
import { writeMessage } from './ui'

const FIELDS = Object.keys(courseInfoSchema.shape) as (keyof CourseInfo)[]

// FR-ADM-01: sửa thông tin khóa ngay ở danh sách. Không sửa slug vì đổi slug làm hỏng link khóa học đã gửi đi.
export function CourseEditDialog({ course, onClose, onSaved }: { course: CourseView; onClose: () => void; onSaved: (title: string) => void }) {
  const [msg, setMsg] = useState('')
  const write = useCmsWrite((b: Partial<CourseInfo>) => cmsWrites.patchCourse(course.id, b))
  const form = useForm<CourseInfo>({
    resolver: zodResolver(courseInfoSchema),
    defaultValues: { title: course.title, description: course.description ?? '', targetType: course.targetType ?? '' },
  })
  const { errors, dirtyFields, isDirty, isSubmitting } = form.formState
  const close = () => confirmDiscard(isDirty) && onClose()

  const submit = form.handleSubmit(async (v) => {
    setMsg('')
    try {
      // Chỉ gửi trường đã đổi để không ghi đè giá trị người khác vừa sửa.
      await write.mutateAsync(Object.fromEntries(FIELDS.filter((k) => dirtyFields[k]).map((k) => [k, v[k]])))
      onSaved(v.title)
    } catch (e) {
      const own = e instanceof ApiError && e.status < 500 && e.status !== 401 && e.status !== 403
      setMsg(own ? applyApiError(e, form.setError, FIELDS) : writeMessage(e))
    }
  })

  return (
    <AdminDialog title="Sửa thông tin khóa học" subtitle={course.title} busy={isSubmitting} onClose={close}>
      <form onSubmit={submit} noValidate className="flex flex-col gap-3">
        <CourseTitleField register={form.register} errors={errors} />
        <CourseDetailFields register={form.register} errors={errors} />
        {course.status === 'PUBLISHED' && <p className="text-[13px] font-semibold text-ink-secondary">Khóa đang xuất bản: học viên thấy thông tin mới ngay sau khi lưu.</p>}
        {msg && (
          <p role="alert" className="font-bold text-danger-fg">
            {msg}
          </p>
        )}
        <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <Button disabled={isSubmitting} onClick={close}>
            Hủy
          </Button>
          <Button type="submit" variant="primary" disabled={isSubmitting || !isDirty}>
            Lưu
          </Button>
        </div>
      </form>
    </AdminDialog>
  )
}
