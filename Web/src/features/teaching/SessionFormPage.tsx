import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { useNavigate, useSearchParams } from 'react-router'
import { z } from 'zod'
import { ApiError } from '../../lib/api'
import { FieldText, PageHead, Section, WriteError, btnPrimary, inputCls, labelCls } from '../admin/ui'
import { useClassDetail, useTeachingClasses } from './api'
import { base, KICKER, localToIso, MODE_LABEL } from './format'
import { useClassSessions, useCreateSession, usePatchSession, type Session } from './scheduleApi'
import { fmtDay, fmtRange, toDateInput, toTimeInput } from './scheduleFormat'
import { Gate, NavLinkBtn, useNum } from './ui'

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
const FIELD_OF: Record<string, keyof Values> = { startsAt: 'start', endsAt: 'end', mode: 'mode', meetingUrl: 'meetingUrl', taughtBy: 'taughtBy', repeatUntil: 'repeatUntil', note: 'note' }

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

  const onError = (e: unknown) => {
    if (!(e instanceof ApiError)) return setFormError(new ApiError(0, 'network', 'Không kết nối được máy chủ, vui lòng thử lại.'))
    let matched = false
    if (e.details && typeof e.details === 'object' && e.code !== 'session_overlap') {
      for (const [k, msg] of Object.entries(e.details)) {
        if (FIELD_OF[k] && typeof msg === 'string') (setError(FIELD_OF[k], { message: msg }), (matched = true))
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
    <form onSubmit={submit} noValidate className="flex flex-col gap-5">
      <Section title="Lớp và thời gian">
        <div className="flex flex-col gap-2">
          <label htmlFor="s-class" className={labelCls}>Lớp</label>
          {edit ? (
            <>
              <input type="hidden" {...register('classId')} />
              <p id="s-class" className="font-extrabold text-ink">{classes.data?.find((c) => c.id === session?.classId)?.name ?? `Lớp #${session?.classId}`}</p>
            </>
          ) : (
            <select id="s-class" aria-invalid={!!errors.classId} className={inputCls} {...register('classId')}>
              <option value="">Chọn lớp</option>
              {classes.data?.filter((c) => c.status === 'OPEN').map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
            </select>
          )}
          {errors.classId && <p role="alert" className="text-sm font-bold text-danger-fg">{errors.classId.message}</p>}
        </div>
        <div className="grid gap-3 md:grid-cols-3">
          <div className="flex flex-col gap-2">
            <label htmlFor="s-date" className={labelCls}>Ngày học</label>
            <input id="s-date" type="date" aria-invalid={!!errors.date} className={inputCls} {...register('date')} />
            {errors.date && <p role="alert" className="text-sm font-bold text-danger-fg">{errors.date.message}</p>}
          </div>
          <div className="flex flex-col gap-2">
            <label htmlFor="s-start" className={labelCls}>Giờ bắt đầu</label>
            <input id="s-start" type="time" aria-invalid={!!errors.start} className={inputCls} {...register('start')} />
            {errors.start && <p role="alert" className="text-sm font-bold text-danger-fg">{errors.start.message}</p>}
          </div>
          <div className="flex flex-col gap-2">
            <label htmlFor="s-end" className={labelCls}>Giờ kết thúc</label>
            <input id="s-end" type="time" aria-invalid={!!errors.end} className={inputCls} {...register('end')} />
            {errors.end && <p role="alert" className="text-sm font-bold text-danger-fg">{errors.end.message}</p>}
          </div>
        </div>
      </Section>
      <Section title="Hình thức">
        <fieldset className="flex flex-wrap gap-4">
          <legend className="sr-only">Hình thức</legend>
          {(['ONLINE', 'OFFLINE'] as const).map((m) => (
            <label key={m} className="flex min-h-11 items-center gap-2 font-bold text-ink">
              <input type="radio" value={m} className="size-5 accent-brand-strong" {...register('mode')} />
              {MODE_LABEL[m]}
            </label>
          ))}
        </fieldset>
      </Section>
      <Section title={edit ? 'Link học' : 'Người dạy và link'}>
        <div className="grid gap-3 md:grid-cols-2">
          {!edit && (
            <div className="flex flex-col gap-2">
              <label htmlFor="s-teacher" className={labelCls}>Người dạy</label>
              <select id="s-teacher" className={inputCls} {...register('taughtBy')}>
                <option value="">Chính tôi</option>
                {staff.data?.staff.filter((s) => s.active !== false).map((s) => <option key={s.userId} value={s.userId}>{s.displayName}</option>)}
              </select>
              {errors.taughtBy && <p role="alert" className="text-sm font-bold text-danger-fg">{errors.taughtBy.message}</p>}
            </div>
          )}
          {online && <FieldText id="s-url" label="Link học trực tuyến" reg={register('meetingUrl')} error={errors.meetingUrl} placeholder="Nhập link Meet hoặc Zoom" />}
        </div>
      </Section>
      {!edit && (
        <div className="flex flex-col gap-2 rounded-md bg-page p-3">
          <label className="flex min-h-11 items-center gap-2 font-bold text-ink">
            <input type="checkbox" className="size-5 accent-brand-strong" {...register('repeat')} />
            Lặp hằng tuần đến ngày
          </label>
          {watch('repeat') && (
            <div className="flex flex-col gap-2">
              <label htmlFor="s-until" className={labelCls}>Lặp đến hết ngày</label>
              <input id="s-until" type="date" aria-invalid={!!errors.repeatUntil} className={inputCls} {...register('repeatUntil')} />
              {errors.repeatUntil && <p role="alert" className="text-sm font-bold text-danger-fg">{errors.repeatUntil.message}</p>}
            </div>
          )}
        </div>
      )}
      <Section title="Ghi chú">
        <FieldText id="s-note" label="Ghi chú" reg={register('note')} error={errors.note} placeholder="Tùy chọn" />
      </Section>
      {formError?.code === 'session_overlap' ? <Overlap e={formError} /> : formError && <WriteError error={formError} />}
      <div className="flex flex-wrap gap-2">
        <button type="submit" disabled={pending} className={btnPrimary}>Lưu buổi học</button>
        <NavLinkBtn to={`${base}/lich`}>Hủy</NavLinkBtn>
      </div>
    </form>
  )
}

// #60, FR-SES-01/02: tạo buổi nhóm (kèm lặp hằng tuần) hoặc sửa giờ/link/ghi chú. Figma tc-edit, tc-invalid.
export function SessionFormPage() {
  const classId = useNum('classId')
  const sessionId = useNum('sessionId')
  const editing = sessionId > 0
  const sessions = useClassSessions(classId, editing, useSearchParams()[0].get('ngay'))
  return (
    <>
      <PageHead kicker={KICKER} title={editing ? 'Sửa buổi học' : 'Tạo buổi học'} sub="Giáo viên được phân công hoặc giáo vụ có thể cập nhật lịch nhóm." />
      {editing ? (
        <Gate q={sessions}>
          {(list) => {
            const s = list.find((x) => x.id === sessionId)
            if (!s) return <p role="alert" className="font-bold text-ink-secondary">Không tìm thấy buổi học.</p>
            return s.marked ? <p role="alert" className="font-bold text-ink-secondary">Buổi đã điểm danh, không đổi giờ hoặc hủy được.</p> : <SessionForm session={s} />
          }}
        </Gate>
      ) : (
        <SessionForm />
      )}
    </>
  )
}
