import { Textarea } from '../../../components/staff'
import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { applyApiError } from '../../../auth/formErrors'
import { ApiError } from '../../../lib/api'
import { Button, ButtonLink, Card, KeyValue, PageHeader } from '../../../components/staff'
import { FieldText } from '../ui'
import { cmsWrites, useCmsWrite, type CourseView } from './api'
import { courseUrl, COURSES, staffLabelCls, StatusPill, writeMessage } from './ui'

const schema = z.object({
  slug: z.string().trim().max(120).regex(/^[a-z0-9]+(-[a-z0-9]+)*$/, 'Chỉ gồm chữ thường, số và dấu gạch ngang'),
  title: z.string().trim().min(1, 'Vui lòng nhập tên khóa học').max(200, 'Tên tối đa 200 ký tự'),
  description: z.string().max(4000, 'Mô tả tối đa 4000 ký tự'),
  targetType: z.string().trim().max(30, 'Tối đa 30 ký tự'),
})
type Values = z.infer<typeof schema>
const FIELDS = ['slug', 'title', 'description', 'targetType']

// FR-ADM-01: tạo khóa học (luôn là bản nháp). Bước kiểm tra là zod phía trước; máy chủ báo thêm 400/409 (slug trùng) tại ô.
export function CourseCreatePage() {
  const [created, setCreated] = useState<CourseView | null>(null)
  const [formError, setFormError] = useState('')
  const write = useCmsWrite(cmsWrites.createCourse)
  const form = useForm<Values>({ resolver: zodResolver(schema), defaultValues: { slug: '', title: '', description: '', targetType: '' } })
  const { errors } = form.formState

  const submit = form.handleSubmit(async (v) => {
    setFormError('')
    try {
      setCreated(await write.mutateAsync({ ...v, description: v.description || undefined, targetType: v.targetType || undefined }))
    } catch (e) {
      setFormError(e instanceof ApiError && e.status < 500 && e.status !== 401 && e.status !== 403 ? applyApiError(e, form.setError, FIELDS) : writeMessage(e))
    }
  })

  if (created) {
    return (
      <div className="flex flex-col gap-4">
        <PageHeader
          breadcrumb={[{ label: 'Khóa học', to: COURSES }, { label: 'Tạo khóa học' }]}
          title="Đã tạo khóa học"
          subtitle="Khóa học ở trạng thái bản nháp, chưa hiển thị cho học viên."
          actions={
            <>
              <ButtonLink to={COURSES}>Về danh sách</ButtonLink>
              <ButtonLink to={courseUrl(created.id)} variant="primary">
                Soạn nội dung
              </ButtonLink>
            </>
          }
        />
        <Card title={created.title} className="max-w-[760px]">
          <KeyValue items={[{ label: 'Slug', value: created.slug }, { label: 'Trạng thái', value: <StatusPill status={created.status} /> }]} />
        </Card>
      </div>
    )
  }
  return (
    <form onSubmit={submit} noValidate className="flex flex-col gap-4">
      <PageHeader
        breadcrumb={[{ label: 'Khóa học', to: COURSES }, { label: 'Tạo khóa học' }]}
        title="Tạo khóa học"
        subtitle="Nhập thông tin cơ bản để tạo bản nháp."
        actions={
          <>
            <ButtonLink to={COURSES}>Hủy</ButtonLink>
            <Button type="submit" variant="primary" disabled={form.formState.isSubmitting}>
              Tạo bản nháp
            </Button>
          </>
        }
      />
      <Card title="Thông tin khóa học" className="max-w-[760px]">
        <div className="flex flex-col gap-3">
          <FieldText id="title" label="Tên khóa học *" reg={form.register('title')} error={errors.title} placeholder="Nhập tên khóa học" />
          <FieldText id="slug" label="Slug *" reg={form.register('slug')} error={errors.slug} placeholder="ví dụ: ielts-foundation" />
          <FieldText id="targetType" label="Mục tiêu học (không bắt buộc)" reg={form.register('targetType')} error={errors.targetType} placeholder="Nhập mục tiêu học" />
          <div className="flex flex-col gap-1.5">
            <label htmlFor="description" className={staffLabelCls}>
              Mô tả (không bắt buộc)
            </label>
            <Textarea id="description" rows={3} placeholder="Giới thiệu ngắn về khóa học" {...form.register('description')} />
            {errors.description && (
              <p role="alert" className="text-xs font-bold text-danger-fg">
                {errors.description.message}
              </p>
            )}
          </div>
          {formError && (
            <p role="alert" className="font-bold text-danger-fg">
              {formError}
            </p>
          )}
        </div>
      </Card>
    </form>
  )
}
