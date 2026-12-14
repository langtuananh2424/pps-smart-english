import { zodResolver } from '@hookform/resolvers/zod'
import { useEffect, useState } from 'react'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { todayIso } from '../../auth/consent'
import { applyApiError } from '../../auth/formErrors'
import { Button, Card } from '../../components/staff'
import { useCandidates, type StaffBody } from './api'
import { Field, FormError } from './ui'

const schema = z
  .object({ userId: z.string().min(1, 'Vui lòng chọn người phụ trách'), from: z.string(), to: z.string() })
  .refine((v) => !v.from || !v.to || v.to >= v.from, { path: ['to'], message: 'Ngày kết thúc phải từ ngày bắt đầu' })
type Values = z.infer<typeof schema>
const FIELDS = ['userId', 'from', 'to']

interface Props {
  role: 'TEACHER' | 'ASSISTANT'
  onSubmit: (b: StaffBody, name: string) => void
  error?: unknown // lỗi của lệnh ghi gần nhất, gắn vào ô tương ứng
  submitLabel: string
}

// Figma gv-staff: chọn người từ danh sách vai tương ứng (B2), ngày bắt đầu/kết thúc phụ trách (có thể để trống).
export function StaffForm({ role, onSubmit, error, submitLabel }: Props) {
  const people = useCandidates(role)
  const [msg, setMsg] = useState('')
  const { register, handleSubmit, setError, formState: { errors } } = useForm<Values>({ resolver: zodResolver(schema), defaultValues: { userId: '', from: '', to: '' } })
  useEffect(() => {
    setMsg(error ? applyApiError(error, setError, FIELDS) : '')
  }, [error, setError])
  const teacher = role === 'TEACHER'
  const send = handleSubmit((v) => {
    // Cùng luật với máy chủ, chặn trước khi mở hộp xác nhận.
    if (teacher && v.from && v.from > todayIso()) return setError('from', { message: 'Giáo viên chính phải bắt đầu phụ trách từ hôm nay trở về trước' })
    const p = people.data?.find((c) => String(c.userId) === v.userId)
    onSubmit({ userId: Number(v.userId), from: v.from || undefined, to: v.to || undefined }, p?.displayName ?? '')
  })
  return (
    <form onSubmit={send} noValidate>
      <Card
        title={teacher ? 'Giáo viên chính' : 'Trợ giảng'}
        action={
          <Button type="submit" variant="primary">
            {submitLabel}
          </Button>
        }
      >
        <div className="grid gap-4 sm:grid-cols-2">
          <div className="sm:col-span-2">
            <Field id={`${role}-user`} label={teacher ? 'Giáo viên' : 'Trợ giảng'} reg={register('userId')} error={errors.userId}>
              <option value="">{teacher ? 'Chọn giáo viên' : 'Chọn trợ giảng'}</option>
              {people.data?.map((c) => (
                <option key={c.userId} value={c.userId}>
                  {c.displayName} ({c.email})
                </option>
              ))}
            </Field>
          </div>
          <Field id={`${role}-from`} type="date" label="Bắt đầu" reg={register('from')} error={errors.from} />
          <Field id={`${role}-to`} type="date" label="Kết thúc" reg={register('to')} error={errors.to} />
        </div>
        {msg && (
          <div className="mt-3">
            <FormError>{msg}</FormError>
          </div>
        )}
      </Card>
    </form>
  )
}
