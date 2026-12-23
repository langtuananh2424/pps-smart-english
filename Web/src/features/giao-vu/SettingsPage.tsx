import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { applyApiError } from '../../auth/formErrors'
import { Button, Card, PageHeader } from '../../components/staff'
import { Gate } from '../teaching/ui'
import { useReminderSettings, useSaveReminderSettings, type ReminderSettings } from './api'
import { Field, FormError } from './ui'

const MIN = 5
const MAX = 10080 // 7 ngày
const toMinutes = (v: { reminderValue: string; reminderUnit: string }): number => Number(v.reminderValue) * (v.reminderUnit === 'h' ? 60 : 1)
const num = z.string().regex(/^\d+$/, 'Nhập số nguyên dương')
const schema = z
  .object({
    reminderValue: num,
    reminderUnit: z.enum(['m', 'h']),
    assignmentReminderHours: num.refine((s) => Number(s) >= 1 && Number(s) <= 720, 'Giờ từ 1 đến 720'),
    allowReassignCompleted: z.boolean(),
  })
  .refine((v) => !/^\d+$/.test(v.reminderValue) || (toMinutes(v) >= MIN && toMinutes(v) <= MAX), {
    path: ['reminderValue'],
    message: 'Nhắc buổi học từ 5 phút đến 7 ngày',
  })
type Values = z.infer<typeof schema>
const FIELDS = ['reminderValue', 'assignmentReminderHours']

// FR-SES-03, D-181: thời điểm nhắc buổi học và hạn nộp bài giao, áp dụng toàn hệ thống.
export function SettingsPage() {
  const q = useReminderSettings()
  return (
    <>
      <PageHeader title="Cài đặt giáo vụ" subtitle="Nhắc lịch cho học viên, người dạy và quy tắc xếp lớp" />
      <Gate q={q}>{(s) => <SettingsForm initial={s} />}</Gate>
    </>
  )
}

function SettingsForm({ initial }: { initial: ReminderSettings }) {
  const save = useSaveReminderSettings()
  const [msg, setMsg] = useState('')
  const [saved, setSaved] = useState(false)
  const hours = initial.reminderMinutes % 60 === 0
  const { register, handleSubmit, setError, formState: { errors } } = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: {
      reminderValue: String(hours ? initial.reminderMinutes / 60 : initial.reminderMinutes),
      reminderUnit: hours ? 'h' : 'm',
      assignmentReminderHours: String(initial.assignmentReminderHours),
      allowReassignCompleted: initial.allowReassignCompleted ?? false,
    },
  })
  const submit = handleSubmit((v) => {
    setMsg('')
    setSaved(false)
    save.mutate(
      { reminderMinutes: toMinutes(v), assignmentReminderHours: Number(v.assignmentReminderHours), allowReassignCompleted: v.allowReassignCompleted },
      {
        onSuccess: () => setSaved(true),
        // Lỗi backend theo reminderMinutes hiện dưới ô số của buổi học.
        onError: (e) => setMsg(applyApiError(e, ((k: string, m: { message: string }) => setError(k === 'reminderMinutes' ? 'reminderValue' : (k as keyof Values), m)) as typeof setError, [...FIELDS, 'reminderMinutes'])),
      },
    )
  })
  return (
    <form onSubmit={submit} noValidate className="flex flex-col gap-4">
      <div className="grid gap-4 lg:grid-cols-2">
        <Card title="Nhắc buổi học">
          <div className="grid gap-4 sm:grid-cols-2">
            <Field id="reminderValue" type="number" label="Nhắc buổi học trước" reg={register('reminderValue')} error={errors.reminderValue} />
            <Field id="reminderUnit" label="Đơn vị" reg={register('reminderUnit')}>
              <option value="m">Phút</option>
              <option value="h">Giờ</option>
            </Field>
          </div>
          <p className="mt-3 text-xs text-ink-secondary">Giới hạn từ 5 phút đến 7 ngày.</p>
        </Card>
        <Card title="Nhắc hạn nộp bài">
          <Field id="assignmentReminderHours" type="number" label="Nhắc hạn nộp bài giao trước (giờ)" reg={register('assignmentReminderHours')} error={errors.assignmentReminderHours} />
        </Card>
        <Card title="Xếp lớp">
          <label className="flex min-h-11 items-center gap-2 text-[13px] font-bold">
            <input type="checkbox" aria-describedby="allowReassignCompleted-hint" className="size-5 accent-brand" {...register('allowReassignCompleted')} />
            Cho xếp lại học viên đã học xong
          </label>
          <p id="allowReassignCompleted-hint" className="mt-3 text-xs text-ink-secondary">Bật để học viên đã học xong lớp của khóa (còn hạn) hiện lại ở Chờ xếp lớp và được xếp vào lớp mới.</p>
        </Card>
      </div>
      {msg && <FormError>{msg}</FormError>}
      {saved && (
        <p role="status" className="text-[13px] font-bold text-brand-strong">
          Đã lưu cài đặt.
        </p>
      )}
      <Button type="submit" variant="primary" disabled={save.isPending} className="self-start">
        Lưu cài đặt
      </Button>
    </form>
  )
}
