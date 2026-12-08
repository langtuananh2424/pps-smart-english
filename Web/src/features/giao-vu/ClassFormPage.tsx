import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { useNavigate } from 'react-router'
import { z } from 'zod'
import { applyApiError } from '../../auth/formErrors'
import { Button, Card, PageHeader } from '../../components/staff'
import { Gate, useNum } from '../teaching/ui'
import { useCourses, useCreateClass, useDetail, usePatchClass, type ClassRow } from './api'
import { classPath, Field, FormError, GV, ModePick } from './ui'

const schema = z
  .object({
    courseId: z.string().min(1, 'Vui lòng chọn khóa học'),
    name: z.string().trim().min(1, 'Tên lớp là bắt buộc').max(150, 'Tên lớp tối đa 150 ký tự'),
    startsOn: z.string().min(1, 'Ngày bắt đầu là bắt buộc'),
    endsOn: z.string().min(1, 'Ngày kết thúc là bắt buộc'),
    capacity: z.string().regex(/^[1-9]\d*$/, 'Sĩ số phải là số nguyên từ 1 trở lên'),
    mode: z.enum(['ONLINE', 'OFFLINE']),
  })
  .refine((v) => !v.startsOn || !v.endsOn || v.endsOn >= v.startsOn, { path: ['endsOn'], message: 'Ngày kết thúc phải từ ngày bắt đầu' })
type Values = z.infer<typeof schema>
const FIELDS = ['courseId', 'name', 'startsOn', 'endsOn', 'capacity', 'mode']

// FR-CLS-01, Figma gv-edit, gv-invalid: tạo lớp (chọn khóa có lớp) hoặc sửa lớp; lỗi máy chủ gắn theo field.
export function ClassCreatePage() {
  return <ClassForm />
}
export function ClassEditPage() {
  const id = useNum('id')
  const q = useDetail(id)
  return <Gate q={q}>{(d) => <ClassForm initial={d.info} />}</Gate>
}

function ClassForm({ initial }: { initial?: ClassRow }) {
  const nav = useNavigate()
  const courses = useCourses()
  const create = useCreateClass()
  const patch = usePatchClass(initial?.id ?? 0)
  const [formError, setFormError] = useState('')
  const form = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: initial
      ? { courseId: String(initial.courseId), name: initial.name, startsOn: initial.startsOn, endsOn: initial.endsOn, capacity: String(initial.capacity), mode: initial.mode }
      : { courseId: '', name: '', startsOn: '', endsOn: '', capacity: '', mode: 'ONLINE' },
  })
  const { register, formState: { errors } } = form
  const busy = create.isPending || patch.isPending

  const submit = form.handleSubmit((v) => {
    setFormError('')
    const body = { name: v.name, startsOn: v.startsOn, endsOn: v.endsOn, mode: v.mode, capacity: Number(v.capacity) }
    const opts = {
      onSuccess: (c: unknown) => nav(classPath((c as ClassRow | undefined)?.id ?? initial?.id ?? 0)),
      onError: (e: unknown) => setFormError(applyApiError(e, form.setError, FIELDS)),
    }
    if (initial) patch.mutate(body, opts)
    else create.mutate({ ...body, courseId: Number(v.courseId) }, opts)
  })

  const title = initial ? 'Sửa lớp' : 'Tạo lớp'
  return (
    <form onSubmit={submit} noValidate className="flex flex-col gap-4">
      <PageHeader
        breadcrumb={[{ label: 'Lớp học', to: `${GV}/lop` }, ...(initial ? [{ label: initial.name, to: classPath(initial.id) }] : []), { label: title }]}
        title={title}
        subtitle="Chỉ chọn khóa có lớp"
        actions={
          <>
            <Button onClick={() => nav(initial ? classPath(initial.id) : `${GV}/lop`)}>Hủy</Button>
            <Button type="submit" variant="primary" disabled={busy}>
              Lưu lớp
            </Button>
          </>
        }
      />
      <div className="grid gap-4 lg:grid-cols-2">
        <Card title="Thông tin">
          <div className="grid gap-4">
            {initial ? (
              <div>
                <p className="text-xs font-bold text-ink-secondary">Khóa học</p>
                <p className="mt-1.5 text-[13px] font-bold">{initial.courseTitle}</p>
              </div>
            ) : (
              <Field id="courseId" label="Khóa học" reg={register('courseId')} error={errors.courseId}>
                <option value="">Chọn khóa có lớp</option>
                {courses.data?.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.title}
                  </option>
                ))}
              </Field>
            )}
            {!initial && courses.data?.length === 0 && (
              <p className="text-[12px] text-ink-secondary">
                Chưa có khóa nào học theo lớp. Đặt Loại khóa thành "Có lớp" ở CMS → Khóa học → Cấu hình.
              </p>
            )}
            <Field id="name" label="Tên lớp" reg={register('name')} error={errors.name} placeholder="Nhập tên lớp" />
          </div>
        </Card>
        <Card title="Thời gian và sĩ số">
          <div className="grid gap-4 sm:grid-cols-2">
            <Field id="startsOn" type="date" label="Ngày bắt đầu" reg={register('startsOn')} error={errors.startsOn} />
            <Field id="endsOn" type="date" label="Ngày kết thúc" reg={register('endsOn')} error={errors.endsOn} />
            <Field id="capacity" type="number" label="Sĩ số tối đa" reg={register('capacity')} error={errors.capacity} placeholder="Nhập số học viên" />
          </div>
        </Card>
        <Card title="Hình thức">
          <ModePick reg={register('mode')} />
        </Card>
      </div>
      {formError && <FormError>{formError}</FormError>}
    </form>
  )
}
