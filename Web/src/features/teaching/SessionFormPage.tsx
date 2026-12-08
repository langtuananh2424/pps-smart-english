import { zodResolver } from '@hookform/resolvers/zod'
import { useState, type ReactNode } from 'react'
import { useForm } from 'react-hook-form'
import { useNavigate, useSearchParams } from 'react-router'
import { z } from 'zod'
import { ApiError } from '../../lib/api'
import { Button, ButtonLink, Card, Field, PageHeader, Select } from '../../components/staff'
import { WriteError } from '../admin/ui'
import { useClassDetail, useTeachingClasses } from './api'
import { base, localToIso, MODE_LABEL } from './format'
import { useClassSessions, useCreateSession, usePatchSession, type Session } from './scheduleApi'
import { fmtDay, fmtRange, toDateInput, toTimeInput } from './scheduleFormat'
import { Gate, Labeled, useNum } from './ui'

const schema = z
  .object({
    classId: z.string().min(1, 'Chọn lớp'),
    date: z.string().min(1, 'Chọn ngày học'),
    start: z.string().min(1, 'Chọn giờ bắt đầu'),
    end: z.string().min(1, 'Chọn giờ kết thúc'),
    mode: z.enum(['ONLINE', 'OFFLINE']),
    meetingUrl: z.string().trim().max(500, 'Link tối đa 500 ký tự'),
    taughtBy: z.string(),
    repeat: z.boolean(),
    repeatUntil: z.string(),
    note: z.string().max(500, 'Ghi chú tối đa 500 ký tự'),
  })
  .superRefine((v, ctx) => {
    const add = (path: string, message: string) => ctx.addIssue({ code: 'custom', path: [path], message })
    if (v.start && v.end && v.end <= v.start) add('end', 'Giờ kết thúc phải sau giờ bắt đầu')
    if (v.mode === 'ONLINE' && !v.meetingUrl) add('meetingUrl', 'Buổi online cần link học')
    if (v.repeat && !v.repeatUntil) add('repeatUntil', 'Chọn ngày kết thúc lặp')
    if (v.repeat && v.repeatUntil && v.date && v.repeatUntil < v.date) add('repeatUntil', 'Ngày kết thúc lặp phải từ ngày học trở đi')
  })
type Values = z.infer<typeof schema>

// Tên trường của backend -> ô trên form.
const FIELD_OF: Record<string, keyof Values> = { startsAt: 'date', endsAt: 'end', mode: 'mode', meetingUrl: 'meetingUrl', taughtBy: 'taughtBy', repeatUntil: 'repeatUntil', note: 'note' }

// 409 session_overlap: nêu buổi trùng (details: conflictSessionId, className, startsAt, endsAt).
function Overlap({ e }: { e: ApiError }) {
  const d = (e.details ?? {}) as { className?: string; startsAt?: string; endsAt?: string }
  return (
    <p role="alert" className="rounded-md bg-danger-bg p-3 font-bold text-danger-fg">
      {e.message}
      {d.className && d.startsAt && d.endsAt ? ` Buổi trùng: lớp ${d.className}, ${fmtDay(d.startsAt)} · ${fmtRange(d.startsAt, d.endsAt)}.` : ''}
    </p>
  )
}

function SessionForm({ session }: { session?: Session }) {
  const nav = useNavigate()
  const [params] = useSearchParams()
  const edit = !!session
  const [formError, setFormError] = useState<ApiError | null>(null)
  const classes = useTeachingClasses()
  const create = useCreateSession()
  const patch = usePatchSession()
  const form = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: {
      classId: session ? String(session.classId) : (params.get('lop') ?? ''),
      date: session ? toDateInput(session.startsAt) : '',
      start: session ? toTimeInput(session.startsAt) : '',
      end: session ? toTimeInput(session.endsAt) : '',
      mode: session?.mode ?? 'ONLINE',
      meetingUrl: session?.meetingUrl ?? '',
      taughtBy: session?.taughtBy ? String(session.taughtBy) : '',
      repeat: false,
      repeatUntil: '',
      note: session?.note ?? '',
    },
  })
  const { register, handleSubmit, watch, setError, formState: { errors } } = form
  const classId = Number(watch('classId'))
  const online = watch('mode') === 'ONLINE'
  const staff = useClassDetail(classId)
  const pending = create.isPending || patch.isPending
  // Lỗi ngày từ máy chủ phụ thuộc cả giờ: đổi giờ thì xóa lỗi cũ (đổi ngày đã tự kiểm lại).
  const clearServerDate = () => errors.date?.type === 'server' && form.clearErrors('date')

  const onError = (e: unknown) => {
    if (!(e instanceof ApiError)) return setFormError(new ApiError(0, 'network', 'Không kết nối được máy chủ, vui lòng thử lại.'))
    let matched = false
    if (e.details && typeof e.details === 'object' && e.code !== 'session_overlap') {
      for (const [k, msg] of Object.entries(e.details)) {
        if (FIELD_OF[k] && typeof msg === 'string') (setError(FIELD_OF[k], { type: 'server', message: msg }), (matched = true))
      }
    }
    if (!matched) setFormError(e)
  }
  const submit = handleSubmit((v) => {
    setFormError(null)
    const body = {
      startsAt: localToIso(`${v.date}T${v.start}`),
      endsAt: localToIso(`${v.date}T${v.end}`),
      mode: v.mode,
      meetingUrl: v.mode === 'ONLINE' ? v.meetingUrl : undefined,
      note: v.note.trim() || (session?.note ? '' : undefined), // '' xóa ghi chú cũ khi sửa
    }
    const done = () => nav(`${base}/lich?lop=${v.classId}&ngay=${v.date}`)
    if (session) return patch.mutate({ classId: session.classId, id: session.id, body }, { onSuccess: done, onError })
    create.mutate(
      { classId, body: { ...body, taughtBy: v.taughtBy ? Number(v.taughtBy) : undefined, repeatUntil: v.repeat ? v.repeatUntil : undefined } },
      { onSuccess: done, onError },
    )
  })

  return (
    <form onSubmit={submit} noValidate className="flex flex-col gap-4">
      <FormHead edit={edit} actions={<><ButtonLink to={`${base}/lich`}>Hủy</ButtonLink><Button type="submit" variant="primary" disabled={pending}>Lưu buổi học</Button></>} />
      <div className="grid gap-4 lg:grid-cols-2 lg:items-start">
        <Card title="Lớp và thời gian">
          <div className="flex flex-col gap-3">
            <Labeled id="s-class" label="Lớp" error={errors.classId?.message}>
              {edit ? (
                <>
                  <input type="hidden" {...register('classId')} />
                  <p id="s-class" className="text-[13px] font-bold text-ink">{classes.data?.find((c) => c.id === session?.classId)?.name ?? `Lớp #${session?.classId}`}</p>
                </>
              ) : (
                <Select id="s-class" aria-invalid={!!errors.classId} {...register('classId')}>
                  <option value="">Chọn lớp</option>
                  {classes.data?.filter((c) => c.status === 'OPEN').map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
                </Select>
              )}
            </Labeled>
            <div className="grid gap-3 sm:grid-cols-3">
              <Labeled id="s-date" label="Ngày học" error={errors.date?.message}>
                <Field id="s-date" type="date" aria-invalid={!!errors.date} {...register('date')} />
              </Labeled>
              <Labeled id="s-start" label="Giờ bắt đầu" error={errors.start?.message}>
                <Field id="s-start" type="time" aria-invalid={!!errors.start} {...register('start', { onChange: clearServerDate })} />
              </Labeled>
              <Labeled id="s-end" label="Giờ kết thúc" error={errors.end?.message}>
                <Field id="s-end" type="time" aria-invalid={!!errors.end} {...register('end', { onChange: clearServerDate })} />
              </Labeled>
            </div>
          </div>
        </Card>
        <Card title="Hình thức">
          <div className="flex flex-col gap-3">
            <fieldset className="flex flex-wrap gap-4">
              <legend className="sr-only">Hình thức</legend>
              {(['ONLINE', 'OFFLINE'] as const).map((m) => (
                <label key={m} className="flex min-h-11 items-center gap-2 text-[13px] font-bold text-ink md:min-h-9">
                  <input type="radio" value={m} className="size-4 accent-brand-strong" {...register('mode')} />
                  {MODE_LABEL[m]}
                </label>
              ))}
            </fieldset>
            {!edit && (
              <Labeled id="s-teacher" label="Người dạy" error={errors.taughtBy?.message}>
                <Select id="s-teacher" {...register('taughtBy')}>
                  <option value="">Chính tôi</option>
                  {staff.data?.staff.filter((s) => s.active !== false).map((s) => <option key={s.userId} value={s.userId}>{s.displayName}</option>)}
                </Select>
              </Labeled>
            )}
            {online && (
              <Labeled id="s-url" label="Link học trực tuyến" error={errors.meetingUrl?.message}>
                <Field id="s-url" placeholder="Nhập link Meet hoặc Zoom" aria-invalid={!!errors.meetingUrl} {...register('meetingUrl')} />
              </Labeled>
            )}
          </div>
        </Card>
        {!edit && (
          <Card title="Lặp lại">
            <div className="flex flex-col gap-3">
              <label className="flex min-h-11 items-center gap-2 text-[13px] font-bold text-ink md:min-h-9">
                <input type="checkbox" className="size-4 accent-brand-strong" {...register('repeat')} />
                Lặp hằng tuần đến ngày
              </label>
              {watch('repeat') && (
                <Labeled id="s-until" label="Lặp đến hết ngày" error={errors.repeatUntil?.message}>
                  <Field id="s-until" type="date" aria-invalid={!!errors.repeatUntil} {...register('repeatUntil')} />
                </Labeled>
              )}
            </div>
          </Card>
        )}
        <Card title="Ghi chú">
          <Labeled id="s-note" label="Ghi chú" error={errors.note?.message}>
            <Field id="s-note" placeholder="Tùy chọn" aria-invalid={!!errors.note} {...register('note')} />
          </Labeled>
        </Card>
      </div>
      {formError?.code === 'session_overlap' ? <Overlap e={formError} /> : formError && <WriteError error={formError} />}
    </form>
  )
}

function FormHead({ edit, actions }: { edit: boolean; actions?: ReactNode }) {
  return (
    <PageHeader
      title={edit ? 'Sửa buổi học' : 'Tạo buổi học'}
      subtitle="Giáo viên được phân công hoặc giáo vụ có thể cập nhật lịch nhóm"
      breadcrumb={[{ label: 'Lịch buổi học', to: `${base}/lich` }, { label: edit ? 'Sửa buổi' : 'Tạo buổi' }]}
      actions={actions}
    />
  )
}

// #60, FR-SES-01/02: tạo buổi nhóm (kèm lặp hằng tuần) hoặc sửa giờ/link/ghi chú. Mẫu FORM.
export function SessionFormPage() {
  const classId = useNum('classId')
  const sessionId = useNum('sessionId')
  const editing = sessionId > 0
  const sessions = useClassSessions(classId, editing, useSearchParams()[0].get('ngay'))
  if (!editing) return <SessionForm />
  const note = (text: string) => (
    <>
      <FormHead edit />
      <p role="alert" className="font-bold text-ink-secondary">{text}</p>
    </>
  )
  return (
    <Gate q={sessions}>
      {(list) => {
        const s = list.find((x) => x.id === sessionId)
        if (!s) return note('Không tìm thấy buổi học.')
        return s.marked ? note('Buổi đã điểm danh, không đổi giờ hoặc hủy được.') : <SessionForm session={s} />
      }}
    </Gate>
  )
}
