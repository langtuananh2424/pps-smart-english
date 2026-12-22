import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm, type UseFormRegister } from 'react-hook-form'
import { z } from 'zod'
import { applyApiError } from '../../../auth/formErrors'
import { ApiError } from '../../../lib/api'
import { Button, ButtonLink, Card, KeyValue, PageHeader } from '../../../components/staff'
import { FieldText } from '../ui'
import { cmsWrites, useCmsWrite, useCourseCategories, type CourseView } from './api'
import { CategorySelect, SkillChecks } from './courseClassify'
import { CourseDetailFields, courseInfoSchema, CourseTitleField, type CourseInfo } from './courseFields'
import { courseUrl, COURSES, StatusPill, writeMessage } from './ui'

const schema = courseInfoSchema.extend({
  slug: z.string().trim().max(120).regex(/^[a-z0-9]+(-[a-z0-9]+)*$/, 'Chỉ gồm chữ thường, số và dấu gạch ngang'),
})
type Values = z.infer<typeof schema>
const FIELDS = ['slug', 'title', 'description', 'targetType']

// FR-ADM-01: tạo khóa học (luôn là bản nháp). Bước kiểm tra là zod phía trước; máy chủ báo thêm 400/409 (slug trùng) tại ô.
export function CourseCreatePage() {
  const [created, setCreated] = useState<CourseView | null>(null)
  const [formError, setFormError] = useState('')
  const write = useCmsWrite(cmsWrites.createCourse)
  const categories = useCourseCategories()
  const [category, setCategory] = useState('') // '' = danh mục đứng đầu (máy chủ tự chọn, D-247)
  const [skills, setSkills] = useState<string[]>([])
  const form = useForm<Values>({ resolver: zodResolver(schema), defaultValues: { slug: '', title: '', description: '', targetType: '' } })
  const { errors } = form.formState
  const infoRegister = form.register as unknown as UseFormRegister<CourseInfo>

  const submit = form.handleSubmit(async (v) => {
    setFormError('')
    try {
      const categoryId = category || (categories.data?.[0] ? String(categories.data[0].id) : '')
      setCreated(
        await write.mutateAsync({
          ...v,
          description: v.description || undefined,
          targetType: v.targetType || undefined,
          categoryId: categoryId ? Number(categoryId) : undefined,
          ...(skills.length > 0 ? { skills } : {}),
        }),
      )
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
          <KeyValue
            items={[
              { label: 'Slug', value: created.slug },
              { label: 'Danh mục', value: created.categoryName ?? '—' },
              { label: 'Trạng thái', value: <StatusPill status={created.status} /> },
            ]}
          />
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
          <CourseTitleField register={infoRegister} errors={errors} />
          <FieldText id="slug" label="Slug *" reg={form.register('slug')} error={errors.slug} placeholder="ví dụ: ielts-foundation" />
          <CourseDetailFields register={infoRegister} errors={errors} />
          {categories.data && categories.data.length > 0 && (
            <CategorySelect categories={categories.data} value={category || String(categories.data[0].id)} onChange={setCategory} />
          )}
          <SkillChecks value={skills} onChange={setSkills} />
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
