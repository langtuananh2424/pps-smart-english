import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { applyApiError } from '../../auth/formErrors'
import { btnPrimary, PageHead, Section } from '../admin/ui'
import { Gate } from '../teaching/ui'
import { useReminderSettings, useSaveReminderSettings, type ReminderSettings } from './api'
import { Field } from './ui'

const MIN = 5
const MAX = 10080 // 7 ngày
const toMinutes = (v: { reminderValue: string; reminderUnit: string }): number => Number(v.reminderValue) * (v.reminderUnit === 'h' ? 60 : 1)
const num = z.string().regex(/^\d+$/, 'Nhập số nguyên dương')
const schema = z
  .object({
    reminderValue: num,
    reminderUnit: z.enum(['m', 'h']),
    assignmentReminderHours: num.refine((s) => Number(s) >= 1 && Number(s) <= 720, 'Giờ từ 1 đến 720'),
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
      <PageHead kicker="Giáo vụ" title="Cài đặt nhắc lịch" sub="Nhắc gửi cho học viên và người dạy của buổi." />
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
    },
  })
  const submit = handleSubmit((v) => {
    setMsg('')
    setSaved(false)
    save.mutate(
      { reminderMinutes: toMinutes(v), assignmentReminderHours: Number(v.assignmentReminderHours) },
      {
        onSuccess: () => setSaved(true),
        // Lỗi backend theo reminderMinutes hiện dưới ô số của buổi học.
        onError: (e) => setMsg(applyApiError(e, ((k: string, m: { message: string }) => setError(k === 'reminderMinutes' ? 'reminderValue' : (k as keyof Values), m)) as typeof setError, [...FIELDS, 'reminderMinutes'])),
      },
    )
  })
  return (
    <form onSubmit={submit} noValidate className="flex flex-col gap-5">
      <Section title="Nhắc buổi học">
        <div className="grid gap-4 md:max-w-lg md:grid-cols-2">
          <Field id="reminderValue" type="number" label="Nhắc buổi học trước" reg={register('reminderValue')} error={errors.reminderValue} />
          <Field id="reminderUnit" label="Đơn vị" reg={register('reminderUnit')}>
            <option value="m">Phút</option>
            <option value="h">Giờ</option>
          </Field>
        </div>
        <p className="font-semibold text-ink-secondary">Giới hạn từ 5 phút đến 7 ngày.</p>
      </Section>
      <Section title="Nhắc hạn nộp bài">
        <div className="md:max-w-xs">
          <Field id="assignmentReminderHours" type="number" label="Nhắc hạn nộp bài giao trước (giờ)" reg={register('assignmentReminderHours')} error={errors.assignmentReminderHours} />
        </div>
      </Section>
      {msg && (
        <p role="alert" className="font-bold text-danger-fg">
          {msg}
        </p>
      )}
      {saved && (
        <p role="status" className="font-bold text-brand-strong">
          Đã lưu cài đặt.
        </p>
      )}
      <button type="submit" disabled={save.isPending} className={`${btnPrimary} self-start`}>
        Lưu cài đặt
      </button>
    </form>
  )
}
