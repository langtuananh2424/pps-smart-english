import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { useNavigate } from 'react-router'
import { z } from 'zod'
import { applyApiError } from '../../auth/formErrors'
import { ApiError } from '../../lib/api'
import { btnOutline, btnPrimary, PageHead, Section } from '../admin/ui'
import { fmtTime, localToIso } from '../teaching/format'
import { Gate, useNum } from '../teaching/ui'
import { useDetail, useTutoring, type Detail } from './api'
import { BackLink, classPath, Field, ModePick } from './ui'

const schema = z
  .object({
    studentId: z.string().min(1, 'Vui lòng chọn học viên'),
    assistantId: z.string().min(1, 'Vui lòng chọn trợ giảng'),
    date: z.string().min(1, 'Ngày là bắt buộc'),
    startTime: z.string().min(1, 'Giờ bắt đầu là bắt buộc'),
    endTime: z.string().min(1, 'Giờ kết thúc là bắt buộc'),
    mode: z.enum(['ONLINE', 'OFFLINE']),
    meetingUrl: z.string().max(500, 'Link tối đa 500 ký tự'),
    note: z.string().max(500, 'Ghi chú tối đa 500 ký tự'),
  })
  .refine((v) => !v.startTime || !v.endTime || v.endTime > v.startTime, { path: ['endTime'], message: 'Giờ kết thúc phải sau giờ bắt đầu' })
type Values = z.infer<typeof schema>
const FIELDS = ['studentId', 'assistantId', 'startsAt', 'endsAt', 'mode', 'meetingUrl', 'note']

export function TutoringPage() {
  const id = useNum('id')
  const q = useDetail(id)
  return <Gate q={q}>{(d) => <Form classId={id} d={d} />}</Gate>
}

// FR-SES-02, Figma gv-tutor: học viên đang học và trợ giảng đang phụ trách của lớp; trùng giờ (409 session_overlap) báo buổi trùng.
function Form({ classId, d }: { classId: number; d: Detail }) {
  const nav = useNavigate()
  const tutoring = useTutoring(classId)
  const [formError, setFormError] = useState('')
  const [conflict, setConflict] = useState('')
  const { register, handleSubmit, setError, formState: { errors } } = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: { studentId: '', assistantId: '', date: '', startTime: '', endTime: '', mode: 'ONLINE', meetingUrl: '', note: '' },
  })
  const students = (d.members ?? []).filter((m) => m.status === 'ACTIVE')
  const assistants = d.staff.filter((s) => s.active && s.role === 'ASSISTANT')

  const submit = handleSubmit((v) =>
    tutoring.mutate(
      {
        studentId: Number(v.studentId),
        assistantId: Number(v.assistantId),
        startsAt: localToIso(`${v.date}T${v.startTime}`),
        endsAt: localToIso(`${v.date}T${v.endTime}`),
        mode: v.mode,
        meetingUrl: v.meetingUrl.trim() || undefined,
        note: v.note.trim() || undefined,
      },
      {
        onSuccess: () => nav(classPath(classId)),
        onError: (e) => {
          // details của session_overlap là thông tin buổi trùng, không phải lỗi theo ô.
          const overlap = e instanceof ApiError && e.code === 'session_overlap'
          setFormError(overlap ? e.message : applyApiError(e, setError, FIELDS))
          const c = overlap ? (e.details as { className?: string; startsAt?: string; endsAt?: string } | undefined) : undefined
          setConflict(c?.startsAt && c.endsAt ? `Trùng với buổi của lớp ${c.className ?? ''}: ${fmtTime(c.startsAt)} - ${fmtTime(c.endsAt)}` : '')
        },
      },
    ),
  )

  return (
    <form onSubmit={submit} noValidate className="flex flex-col gap-5">
      <BackLink to={classPath(classId)}>Về chi tiết lớp</BackLink>
      <PageHead kicker="Giáo vụ" title="Tạo buổi kèm 1-1" sub={`${d.info.name} · chọn học viên và trợ giảng thuộc cùng lớp.`} />
      <Section title="Người tham gia">
        <div className="grid gap-4 md:grid-cols-2">
          <Field id="studentId" label="Học viên" reg={register('studentId')} error={errors.studentId}>
            <option value="">Chọn từ lớp</option>
            {students.map((s) => (
              <option key={s.userId} value={s.userId}>
                {s.displayName}
              </option>
            ))}
          </Field>
          <Field id="assistantId" label="Trợ giảng" reg={register('assistantId')} error={errors.assistantId}>
            <option value="">Chọn trợ giảng của lớp</option>
            {assistants.map((s) => (
              <option key={s.id} value={s.userId}>
                {s.displayName}
              </option>
            ))}
          </Field>
        </div>
      </Section>
      <Section title="Thời gian">
        <div className="grid gap-4 md:grid-cols-3">
          <Field id="date" type="date" label="Ngày" reg={register('date')} error={errors.date} />
          <Field id="startTime" type="time" label="Giờ bắt đầu" reg={register('startTime')} error={errors.startTime} />
          <Field id="endTime" type="time" label="Giờ kết thúc" reg={register('endTime')} error={errors.endTime} />
        </div>
      </Section>
      <Section title="Hình thức">
        <ModePick reg={register('mode')} />
      </Section>
      <Section title="Link học Online và ghi chú">
        <Field id="meetingUrl" label="Link" reg={register('meetingUrl')} error={errors.meetingUrl} placeholder="Nhập link Meet hoặc Zoom" />
        <Field id="note" label="Ghi chú" reg={register('note')} error={errors.note} placeholder="Ghi chú cho buổi (không bắt buộc)" />
      </Section>
      {(formError || conflict) && (
        <p role="alert" className="font-bold text-danger-fg">
          {formError} {conflict}
        </p>
      )}
      <div className="flex flex-wrap gap-2">
        <button type="submit" disabled={tutoring.isPending} className={btnPrimary}>
          Lưu buổi kèm
        </button>
        <button type="button" onClick={() => nav(classPath(classId))} className={btnOutline}>
          Hủy
        </button>
      </div>
    </form>
  )
}
