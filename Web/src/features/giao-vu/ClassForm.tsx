import { zodResolver } from '@hookform/resolvers/zod'
import { useEffect, useState } from 'react'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { applyApiError } from '../../auth/formErrors'
import { Button } from '../../components/staff'
import { useCourses, useCreateClass, usePatchClass, type ClassRow } from './api'
import type { FormState } from './FormDialog'
import { Field, FormError, ModePick } from './ui'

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

interface Props {
  initial?: ClassRow // có thì là sửa lớp
  onSaved: (c: ClassRow) => void
  onCancel: () => void
  onState?: (s: FormState) => void // báo form đang sửa dở / đang gửi cho hộp thoại
}

// FR-CLS-01, Figma gv-edit, gv-invalid: form tạo (trang) và sửa (hộp thoại); lỗi máy chủ gắn theo field.
export function ClassForm({ initial, onSaved, onCancel, onState }: Props) {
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
  const { register, formState: { errors, isDirty } } = form
  const busy = create.isPending || patch.isPending
  useEffect(() => onState?.({ dirty: isDirty, busy }), [onState, isDirty, busy])

  const submit = form.handleSubmit((v) => {
    setFormError('')
    const body = { name: v.name, startsOn: v.startsOn, endsOn: v.endsOn, mode: v.mode, capacity: Number(v.capacity) }
    const opts = {
      onSuccess: (c: unknown) => onSaved((c as ClassRow | undefined) ?? (initial as ClassRow)),
      onError: (e: unknown) => setFormError(applyApiError(e, form.setError, FIELDS)),
    }
    if (initial) patch.mutate(body, opts)
    else create.mutate({ ...body, courseId: Number(v.courseId) }, opts)
  })

  return (
    <form onSubmit={submit} noValidate className="flex flex-col gap-4">
      <div className="grid gap-4 sm:grid-cols-2">
        {initial ? (
          <div className="sm:col-span-2">
            <p className="text-xs font-bold text-ink-secondary">Khóa học</p>
            <p className="mt-1.5 text-[13px] font-bold">{initial.courseTitle}</p>
          </div>
        ) : (
          <div className="sm:col-span-2">
            <Field id="courseId" label="Khóa học" reg={register('courseId')} error={errors.courseId}>
              <option value="">Chọn khóa có lớp</option>
              {courses.data?.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.title}
                </option>
              ))}
            </Field>
            {courses.data?.length === 0 && (
              <p className="mt-2 text-[12px] text-ink-secondary">Chưa có khóa nào học theo lớp. Đặt Loại khóa thành "Có lớp" ở CMS → Khóa học → Cấu hình.</p>
            )}
          </div>
        )}
        <div className="sm:col-span-2">
          <Field id="name" label="Tên lớp" reg={register('name')} error={errors.name} placeholder="Nhập tên lớp" />
        </div>
        <Field id="startsOn" type="date" label="Ngày bắt đầu" reg={register('startsOn')} error={errors.startsOn} />
        <Field id="endsOn" type="date" label="Ngày kết thúc" reg={register('endsOn')} error={errors.endsOn} />
        <Field id="capacity" type="number" label="Sĩ số tối đa" reg={register('capacity')} error={errors.capacity} placeholder="Nhập số học viên" />
        <div className="sm:col-span-2">
          <ModePick reg={register('mode')} />
        </div>
      </div>
      {formError && <FormError>{formError}</FormError>}
      <div className="flex flex-wrap justify-end gap-2">
        <Button onClick={onCancel}>Hủy</Button>
        <Button type="submit" variant="primary" disabled={busy}>
          Lưu lớp
        </Button>
      </div>
    </form>
  )
}
