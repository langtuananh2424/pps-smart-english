import { zodResolver } from '@hookform/resolvers/zod'
import { useState, type ComponentProps } from 'react'
import { useFieldArray, useForm, type Control, type FieldErrors, type UseFormRegister } from 'react-hook-form'
import { z } from 'zod'
import { ApiError } from '../../../../lib/api'
import { applyApiError } from '../../../../auth/formErrors'
import { Button, Card, Field, Label, PageHeader, Status, Textarea } from '../../../../components/staff'
import { LeaveGuard } from '../../../practice/LeaveGuard'
import { Confirm } from '../../../teaching/ui'
import { fmtTime, Loading, RetryError } from '../../ui'
import { MoveButton } from '../staffForm'
import { useQaConfig, useQaConfigWrite, type QaConfig, type SelfLevel } from './api'

const LEVEL_NAME: Record<SelfLevel, string> = { MAT_GOC: 'Mất gốc', CO_BAN: 'Cơ bản', TRUNG_CAP: 'Trung cấp', KHA: 'Khá' }
const STEP_NAME = ['Câu 1 · Trình độ', 'Câu 2 · Mục tiêu (chọn tối đa 2)', 'Câu 3 · Band mục tiêu', 'Câu 4 · Thời gian và kỹ năng']
type ListName = 'selfLevels' | 'goals' | 'weeklyHours' | 'skills'
const LIST_NAME: Record<ListName, string> = { selfLevels: 'Lựa chọn trình độ', goals: 'Lựa chọn mục tiêu', weeklyHours: 'Lựa chọn thời gian mỗi tuần', skills: 'Lựa chọn kỹ năng' }

// Khớp QaContentDtos ở backend.
const opt = z.object({
  code: z.string(),
  label: z.string().trim().min(1, 'Nhập nhãn').max(60, 'Tối đa 60 ký tự'),
  description: z.string().trim().max(160, 'Tối đa 160 ký tự'),
  enabled: z.boolean(),
})
const list = z.array(opt).refine((l) => l.some((o) => o.enabled), 'Cần ít nhất một lựa chọn đang hiện')
const band = z.string().trim().refine((v) => /^\d(\.[05])?$/.test(v), 'Band từ 0 đến 9, bước 0.5')
const schema = z
  .object({
    steps: z.array(
      z.object({
        topic: z.string().trim().min(1, 'Nhập chủ đề').max(40, 'Tối đa 40 ký tự'),
        title: z.string().trim().min(1, 'Nhập câu hỏi').max(120, 'Tối đa 120 ký tự'),
        description: z.string().trim().max(240, 'Tối đa 240 ký tự'),
      }),
    ),
    selfLevels: list,
    goals: list,
    weeklyHours: list,
    skills: list,
    bands: z.array(z.object({ level: z.string(), band })),
  })
  .superRefine((v, ctx) => {
    // Trình độ cao hơn không được ra band thấp hơn (backend kiểm cùng luật).
    v.bands.forEach((b, i) => {
      const prev = v.bands[i - 1]
      if (prev && band.safeParse(b.band).success && band.safeParse(prev.band).success && Number(b.band) < Number(prev.band)) {
        ctx.addIssue({ code: 'custom', path: ['bands', i, 'band'], message: `Không thấp hơn band của ${LEVEL_NAME[prev.level as SelfLevel]}` })
      }
    })
  })
type Values = z.infer<typeof schema>

const toValues = (c: QaConfig): Values => {
  const o = (l: QaConfig['content']['goals']) => l.map((x) => ({ code: x.code, label: x.label, description: x.description ?? '', enabled: x.enabled }))
  return {
    steps: c.content.steps.map((s) => ({ topic: s.topic, title: s.title, description: s.description ?? '' })),
    selfLevels: o(c.content.selfLevels),
    goals: o(c.content.goals),
    weeklyHours: o(c.content.weeklyHours),
    skills: o(c.content.skills),
    bands: c.selfLevelBand.map((b) => ({ level: b.level, band: Number(b.band).toFixed(1) })),
  }
}

// #130, FR-GOAL-01, QT-EXAM-05: Phòng Đào tạo sửa chữ của bộ Q&A gợi ý khóa và bảng quy đổi trình độ tự chọn (D-55, D-56).
export function QaEditorPage() {
  const q = useQaConfig()
  return (
    <div className="flex flex-col gap-4">
      <PageHeader
        title="Bộ Q&A gợi ý khóa"
        subtitle="Sửa chữ của 4 câu hỏi, thứ tự và nhãn lựa chọn, bảng quy đổi trình độ tự chọn sang band. Mã câu trả lời giữ nguyên nên câu trả lời đã lưu không đổi nghĩa."
        breadcrumb={[{ label: 'CMS', to: '/quan-tri/cms' }, { label: 'Bộ Q&A gợi ý khóa' }]}
        status={q.data && (q.data.customized ? <Status tone="brand">Đã chỉnh</Status> : <Status tone="neutral">Bản mặc định</Status>)}
      />
      {q.isPending ? (
        <Loading text="Đang tải bộ Q&A…" />
      ) : q.isError ? (
        <RetryError error={q.error} onRetry={() => q.refetch()} title="Không thể tải bộ Q&A" />
      ) : (
        <QaForm config={q.data} />
      )}
    </div>
  )
}

function QaForm({ config }: { config: QaConfig }) {
  const w = useQaConfigWrite()
  const [msg, setMsg] = useState('')
  const [saved, setSaved] = useState('')
  const [confirmReset, setConfirmReset] = useState(false)
  const { register, control, handleSubmit, reset, setError, formState: { errors, isDirty } } = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: toValues(config),
  })
  const busy = w.save.isPending || w.reset.isPending

  const submit = handleSubmit((v) => {
    setMsg('')
    setSaved('')
    const o = (l: Values['goals']) => l.map((x) => ({ ...x, description: x.description || null }))
    w.save.mutate(
      {
        content: { steps: v.steps.map((s) => ({ ...s, description: s.description || null })), selfLevels: o(v.selfLevels), goals: o(v.goals), weeklyHours: o(v.weeklyHours), skills: o(v.skills) },
        selfLevelBand: v.bands.map((b) => ({ level: b.level as SelfLevel, band: Number(b.band) })),
      },
      {
        onSuccess: (c) => {
          reset(toValues(c))
          setSaved('Đã lưu. Trang Q&A dùng bản mới ngay.')
        },
        // Lỗi theo danh sách (vd. selfLevelBand) không gắn được vào một ô: hiện thông điệp chung kèm lý do.
        onError: (e) => {
          const general = applyApiError(e, setError, ['steps', 'selfLevels', 'goals', 'weeklyHours', 'skills'])
          const d = e instanceof ApiError ? (e.details as Record<string, unknown> | undefined) : undefined
          const band = typeof d?.selfLevelBand === 'string' ? d.selfLevelBand : ''
          setMsg([general, band].filter(Boolean).join(' '))
        },
      },
    )
  })

  const doReset = () =>
    w.reset.mutate(undefined, {
      onSuccess: (c) => {
        reset(toValues(c))
        setConfirmReset(false)
        setMsg('')
        setSaved('Đã khôi phục bản mặc định.')
      },
    })

  const lists: [number, ListName[]][] = [[0, ['selfLevels']], [1, ['goals']], [2, []], [3, ['weeklyHours', 'skills']]]
  return (
    <form onSubmit={submit} noValidate className="flex flex-col gap-4">
      <LeaveGuard active={isDirty && !busy} title="Rời trang khi chưa lưu?" note="Các thay đổi của bộ Q&A chưa lưu sẽ mất." />
      <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-[13px] text-ink-secondary">
        {config.updatedAt && <span>Cập nhật lần cuối {fmtTime(config.updatedAt)}</span>}
        <a href="/goi-y-khoa" target="_blank" rel="noopener noreferrer" className="inline-flex min-h-11 items-center font-bold text-brand-strong underline md:min-h-9">
          Xem trang Q&A (tab mới)
        </a>
      </div>
      {lists.map(([i, names]) => (
        <Card key={i} title={STEP_NAME[i]}>
          <div className="flex flex-col gap-4">
            <div className="grid gap-3 md:grid-cols-[1fr_2fr]">
              <TextInput id={`steps-${i}-topic`} label="Chủ đề (dòng nhỏ phía trên)" error={errors.steps?.[i]?.topic?.message} {...register(`steps.${i}.topic`)} />
              <TextInput id={`steps-${i}-title`} label="Câu hỏi" error={errors.steps?.[i]?.title?.message} {...register(`steps.${i}.title`)} />
            </div>
            <div>
              <Label htmlFor={`steps-${i}-description`}>Gợi ý dưới câu hỏi</Label>
              <Textarea id={`steps-${i}-description`} rows={2} aria-invalid={!!errors.steps?.[i]?.description} {...register(`steps.${i}.description`)} />
              <ErrorText id={`steps-${i}-description`} msg={errors.steps?.[i]?.description?.message} />
            </div>
            {i === 2 && <p className="text-[13px] text-ink-secondary">Thang band mục tiêu cố định từ 4.0 đến 8.0, bước 0.5 (D-55), không sửa ở đây.</p>}
            {names.map((n) => (
              <OptionList key={n} name={n} control={control} register={register} errors={errors} />
            ))}
          </div>
        </Card>
      ))}
      <Card title="Quy đổi trình độ tự chọn sang band">
        <p className="mb-3 text-[13px] text-ink-secondary">
          Dùng để gợi ý khóa cho khách và học viên chưa làm kiểm tra đầu vào (D-56). Đổi bảng này chỉ ảnh hưởng gợi ý tính từ lúc lưu.
        </p>
        <div className="grid grid-cols-2 gap-3 md:grid-cols-4">
          {config.selfLevelBand.map((b, i) => (
            <TextInput
              key={b.level}
              id={`band-${b.level}`}
              label={LEVEL_NAME[b.level]}
              inputMode="decimal"
              error={errors.bands?.[i]?.band?.message}
              {...register(`bands.${i}.band`)}
            />
          ))}
        </div>
      </Card>
      <div aria-live="polite">
        {msg && (
          <p role="alert" className="text-[13px] font-bold text-danger-fg">
            {msg}
          </p>
        )}
        {w.reset.isError && (
          <p role="alert" className="text-[13px] font-bold text-danger-fg">
            Không khôi phục được. Vui lòng thử lại.
          </p>
        )}
        {saved && !isDirty && (
          <p role="status" className="text-[13px] font-bold text-brand-strong">
            {saved}
          </p>
        )}
      </div>
      <div className="flex flex-wrap gap-2">
        <Button type="submit" variant="primary" disabled={busy}>
          {w.save.isPending ? 'Đang lưu…' : 'Lưu bộ Q&A'}
        </Button>
        <Button disabled={!isDirty || busy} onClick={() => reset()}>
          Hoàn tác
        </Button>
        {config.customized && (
          <Button variant="ghost" disabled={busy} onClick={() => setConfirmReset(true)}>
            Khôi phục mặc định
          </Button>
        )}
      </div>
      {confirmReset && (
        <Confirm
          title="Khôi phục bản mặc định?"
          body="Toàn bộ chữ, thứ tự lựa chọn và bảng quy đổi đã chỉnh sẽ bị thay bằng bản mặc định. Câu trả lời học viên đã lưu không bị ảnh hưởng."
          yes="Khôi phục"
          busy={w.reset.isPending}
          onYes={doReset}
          onNo={() => setConfirmReset(false)}
        />
      )}
    </form>
  )
}

const ErrorText = ({ id, msg }: { id: string; msg?: string }) =>
  msg ? (
    <p id={`${id}-err`} role="alert" className="mt-1 text-xs font-bold text-danger-fg">
      {msg}
    </p>
  ) : null

function TextInput({ id, label, error, ...rest }: { id: string; label: string; error?: string } & ComponentProps<'input'>) {
  return (
    <div className="min-w-0">
      <Label htmlFor={id}>{label}</Label>
      <Field id={id} aria-invalid={!!error} aria-describedby={error ? `${id}-err` : undefined} {...rest} />
      <ErrorText id={id} msg={error} />
    </div>
  )
}

// Một danh sách lựa chọn: sửa nhãn, mô tả, ẩn/hiện, đổi thứ tự. Không thêm/xóa vì mã câu trả lời cố định.
function OptionList({ name, control, register, errors }: { name: ListName; control: Control<Values>; register: UseFormRegister<Values>; errors: FieldErrors<Values> }) {
  const arr = useFieldArray({ control, name })
  const listErr = errors[name]?.root?.message ?? (errors[name] as { message?: string } | undefined)?.message
  return (
    <fieldset className="flex flex-col gap-2" aria-describedby={listErr ? `${name}-err` : undefined}>
      <legend className="mb-1 text-xs font-bold text-ink-secondary">{LIST_NAME[name]}</legend>
      <ul className="flex flex-col gap-2">
        {arr.fields.map((f, i) => {
          const e = errors[name]?.[i]
          const id = `${name}-${i}`
          return (
            <li key={f.id} className="grid gap-2 rounded-[8px] border border-line p-2 md:grid-cols-[1fr_1.6fr_auto] md:items-start">
              <TextInput id={`${id}-label`} label={`Nhãn · ${f.code}`} error={e?.label?.message} {...register(`${name}.${i}.label`)} />
              <TextInput id={`${id}-description`} label="Mô tả ngắn" error={e?.description?.message} {...register(`${name}.${i}.description`)} />
              <div className="flex items-center gap-1 md:pt-5">
                <label className="inline-flex min-h-11 items-center gap-2 px-1 text-[13px] font-bold text-ink md:min-h-9">
                  <input type="checkbox" className="size-4 accent-brand" {...register(`${name}.${i}.enabled`)} />
                  Hiện
                </label>
                <MoveButton dir="up" aria-label={`Đưa ${f.label} lên`} disabled={i === 0} onClick={() => arr.move(i, i - 1)} />
                <MoveButton dir="down" aria-label={`Đưa ${f.label} xuống`} disabled={i === arr.fields.length - 1} onClick={() => arr.move(i, i + 1)} />
              </div>
            </li>
          )
        })}
      </ul>
      <ErrorText id={name} msg={listErr} />
      <p className="text-xs text-ink-secondary">Lựa chọn bị ẩn không hiện với lượt làm mới; câu trả lời cũ đã chọn nó vẫn giữ nguyên.</p>
    </fieldset>
  )
}
