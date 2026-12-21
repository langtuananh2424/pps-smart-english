import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { Controller, useForm } from 'react-hook-form'
import { useParams } from 'react-router'
import { z } from 'zod'
import { applyApiError } from '../../../auth/formErrors'
import { ApiError } from '../../../lib/api'
import { Button, ButtonLink, buttonClass, Card, labelClass, PageHeader, Select } from '../../../components/staff'
import { FieldText, Loading, RetryError } from '../ui'
import { cmsWrites, useCmsWrite, useCourseCategories, useCourseTree, type CourseView } from './api'
import { CategorySelect, SkillChecks } from './courseClassify'
import { uploadImage } from './questions/upload'
import { COURSES, courseUrl, StatusPill, writeMessage } from './ui'

const int = (min: number, max: number, label: string) =>
  z.string().regex(/^\d+$/, `${label} phải là số nguyên`).refine((v) => Number(v) >= min && Number(v) <= max, `${label} từ ${min} đến ${max}`)
// Band: trống hoặc số 0–9 bước 0.5 (khớp backend); hai đầu cùng có hoặc cùng trống, đầu vào < đầu ra.
const bandOk = (v: string) => v === '' || (/^\d(\.\d)?$/.test(v) && Number(v) % 0.5 === 0)
const band = (label: string) => z.string().trim().refine(bandOk, `${label} từ 0 đến 9, bước 0.5`)
const base = z.object({
  deliveryMode: z.enum(['SELF_PACED', 'CLASS_BASED']),
  sequential: z.boolean(),
  ielts: z.boolean(),
  lessonCompletePercent: int(1, 100, 'Tỷ lệ xem bài giảng'),
  examUnlockPercent: int(0, 100, 'Ngưỡng mở kiểm tra cuối khóa'),
  examRetakes: int(0, 1000, 'Số lần thi lại'),
  aiPeriod: z.enum(['WEEK', 'MONTH']),
  aiPeriodQuota: int(0, 100000, 'Số lượt chấm AI mỗi kỳ'),
  bandFrom: band('Band đầu vào'),
  bandTo: band('Band đầu ra'),
})
// Zod bỏ qua bước này khi một ô đã sai định dạng, nên ở đây hai giá trị luôn hợp lệ.
const schema = base.superRefine((v, ctx) => {
  if ((v.bandFrom === '') !== (v.bandTo === '')) {
    ctx.addIssue({ code: 'custom', path: [v.bandFrom === '' ? 'bandFrom' : 'bandTo'], message: 'Nhập đủ cả band đầu vào và đầu ra' })
  } else if (v.bandFrom !== '' && Number(v.bandFrom) >= Number(v.bandTo)) {
    ctx.addIssue({ code: 'custom', path: ['bandTo'], message: 'Band đầu ra phải lớn hơn band đầu vào' })
  }
})
type Values = z.infer<typeof schema>
const FIELDS = Object.keys(base.shape)

const MODES = [
  { value: 'SELF_PACED', label: 'Tự học' },
  { value: 'CLASS_BASED', label: 'Có lớp' },
] as const

function SettingsForm({ course }: { course: CourseView }) {
  const [msg, setMsg] = useState('')
  const [saved, setSaved] = useState(false)
  const write = useCmsWrite((b: object) => cmsWrites.patchCourse(course.id, b))
  const form = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: {
      deliveryMode: course.deliveryMode === 'CLASS_BASED' ? 'CLASS_BASED' : 'SELF_PACED',
      sequential: course.sequential,
      ielts: !!course.ielts,
      lessonCompletePercent: String(course.lessonCompletePercent),
      examUnlockPercent: String(course.examUnlockPercent),
      examRetakes: String(course.examRetakes),
      aiPeriod: course.aiPeriod === 'MONTH' ? 'MONTH' : 'WEEK',
      aiPeriodQuota: String(course.aiPeriodQuota ?? 20),
      bandFrom: course.bandFrom == null ? '' : String(course.bandFrom),
      bandTo: course.bandTo == null ? '' : String(course.bandTo),
    },
  })
  const { errors } = form.formState
  const submit = form.handleSubmit(async (v) => {
    setMsg('')
    setSaved(false)
    try {
      // Chỉ gửi trường đã đổi để không ghi đè giá trị người khác vừa sửa.
      const d = form.formState.dirtyFields
      const body: Record<string, unknown> = {}
      if (d.deliveryMode) body.deliveryMode = v.deliveryMode
      if (d.sequential) body.sequential = v.sequential
      if (d.ielts) body.ielts = v.ielts
      if (d.aiPeriod) body.aiPeriod = v.aiPeriod
      for (const k of ['lessonCompletePercent', 'examUnlockPercent', 'examRetakes', 'aiPeriodQuota'] as const) if (d[k]) body[k] = Number(v[k])
      // Backend cần đủ cặp band; xóa trắng cả hai thì gửi clearBand.
      if (d.bandFrom || d.bandTo) {
        if (v.bandFrom === '') body.clearBand = true
        else Object.assign(body, { bandFrom: Number(v.bandFrom), bandTo: Number(v.bandTo) })
      }
      await write.mutateAsync(body)
      form.reset(v) // giá trị vừa lưu thành mốc mới, để lần lưu sau so đúng với máy chủ
      setSaved(true)
    } catch (e) {
      const own = e instanceof ApiError && e.status < 500 && e.status !== 401 && e.status !== 403
      setMsg(own ? applyApiError(e, form.setError, FIELDS) : writeMessage(e))
    }
  })
  const row = 'flex min-h-11 md:min-h-10 items-center justify-between gap-4 text-[13px] font-bold text-ink'
  return (
    <form onSubmit={submit} noValidate className="flex flex-col gap-4">
      <div className="grid gap-4 lg:grid-cols-2 lg:items-start">
        <Card title="Loại khóa">
          <div className="flex flex-col gap-3">
            <Controller
              control={form.control}
              name="deliveryMode"
              render={({ field }) => (
                <div role="radiogroup" aria-label="Loại khóa" className="flex flex-col gap-2 sm:flex-row">
                  {MODES.map((m) => (
                    <button
                      key={m.value}
                      type="button"
                      role="radio"
                      aria-checked={field.value === m.value}
                      onClick={() => field.onChange(m.value)}
                      className={`min-h-11 flex-1 rounded-[8px] border px-3 text-left text-[13px] font-bold text-ink focus-visible:outline-2 focus-visible:outline-brand md:min-h-9 ${field.value === m.value ? 'border-brand-strong bg-subtle' : 'border-line-input bg-surface'}`}
                    >
                      {m.label}
                    </button>
                  ))}
                </div>
              )}
            />
            <label className={row}>
              Học tuần tự
              <input type="checkbox" role="switch" {...form.register('sequential')} className="size-5 accent-[#c2410c]" />
            </label>
            <label className={row}>
              Khóa IELTS
              <input type="checkbox" role="switch" {...form.register('ielts')} className="size-5 accent-[#c2410c]" />
            </label>
          </div>
        </Card>
        <Card title="Dải band">
          <div className="grid gap-3 md:grid-cols-2">
            <FieldText id="bandFrom" label="Band đầu vào" reg={form.register('bandFrom')} error={errors.bandFrom} placeholder="Ví dụ 5.0" hint="Từ 0 đến 9, bước 0.5" />
            <FieldText id="bandTo" label="Band đầu ra" reg={form.register('bandTo')} error={errors.bandTo} placeholder="Ví dụ 6.5" hint="Để trống cả hai nếu không có" />
          </div>
        </Card>
        <Card title="Điều kiện và lịch">
          <div className="grid gap-3 md:grid-cols-2">
            <FieldText id="lessonCompletePercent" label="Tỷ lệ xem bài giảng để mở Unit" reg={form.register('lessonCompletePercent')} error={errors.lessonCompletePercent} placeholder="Nhập tỷ lệ %" hint="Từ 1 đến 100" />
            <FieldText id="examUnlockPercent" label="Ngưỡng mở kiểm tra cuối khóa" reg={form.register('examUnlockPercent')} error={errors.examUnlockPercent} placeholder="80% mặc định" hint="Từ 0 đến 100" />
          </div>
        </Card>
        <Card title="Lượt chấm AI của khóa">
          <div className="grid gap-3 md:grid-cols-2">
            <div className="flex flex-col gap-1.5">
              <label htmlFor="aiPeriod" className={labelClass}>Chu kỳ nạp lại</label>
              <Select id="aiPeriod" {...form.register('aiPeriod')}>
                <option value="WEEK">Mỗi tuần</option>
                <option value="MONTH">Mỗi tháng</option>
              </Select>
            </div>
            <FieldText id="aiPeriodQuota" label="Số lượt mỗi kỳ" reg={form.register('aiPeriodQuota')} error={errors.aiPeriodQuota} placeholder="20 lượt mặc định" hint="Học viên còn hạn nhận đủ số lượt này mỗi kỳ" />
          </div>
        </Card>
        <Card title="Bài kiểm tra trong khóa">
          <FieldText id="examRetakes" label="Kiểm tra cuối khóa · Số lần thi lại" reg={form.register('examRetakes')} error={errors.examRetakes} placeholder="0 lần thi lại mặc định" hint="Không tính lần thi đầu" />
        </Card>
      </div>
      {msg && (
        <p role="alert" className="font-bold text-danger-fg">
          {msg}
        </p>
      )}
      {saved && (
        <p role="status" className="font-bold text-success-fg">
          Đã lưu cấu hình.
        </p>
      )}
      <div className="flex flex-wrap gap-2">
        <Button type="submit" variant="primary" disabled={form.formState.isSubmitting || !form.formState.isDirty}>
          Lưu cấu hình
        </Button>
        <ButtonLink to={courseUrl(course.id)}>Hủy</ButtonLink>
      </div>
    </form>
  )
}

const sameSet = (a: string[], b: string[]) => a.length === b.length && a.every((x) => b.includes(x))

// D-228, D-247: danh mục và kỹ năng; lưu riêng để không lẫn với form cấu hình học.
function ClassifySection({ course }: { course: CourseView }) {
  const categories = useCourseCategories()
  const [category, setCategory] = useState(course.categoryId == null ? '' : String(course.categoryId))
  const [skills, setSkills] = useState<string[]>(course.skills ?? [])
  const [msg, setMsg] = useState('')
  const [saved, setSaved] = useState(false)
  const write = useCmsWrite((b: object) => cmsWrites.patchCourse(course.id, b))
  const categoryChanged = category !== '' && category !== String(course.categoryId ?? '')
  const skillsChanged = !sameSet(skills, course.skills ?? [])
  const save = async () => {
    setMsg('')
    setSaved(false)
    try {
      await write.mutateAsync({ ...(categoryChanged ? { categoryId: Number(category) } : {}), ...(skillsChanged ? { skills } : {}) })
      setSaved(true)
    } catch (e) {
      setMsg(writeMessage(e))
    }
  }
  return (
    <Card title="Danh mục và kỹ năng">
      <div className="flex flex-col gap-3">
        {categories.isError && <RetryError error={categories.error} onRetry={() => categories.refetch()} />}
        {categories.data && (
          <CategorySelect
            categories={course.categoryId == null && category === '' ? [{ id: 0, name: 'Chưa có danh mục', sortOrder: -1, courseCount: 0 }, ...categories.data] : categories.data}
            value={category || '0'}
            onChange={(v) => setCategory(v === '0' ? '' : v)}
          />
        )}
        <SkillChecks value={skills} onChange={setSkills} />
        {msg && (
          <p role="alert" className="font-bold text-danger-fg">
            {msg}
          </p>
        )}
        {saved && (
          <p role="status" className="font-bold text-success-fg">
            Đã lưu danh mục và kỹ năng.
          </p>
        )}
        <div>
          <Button variant="primary" disabled={write.isPending || (!categoryChanged && !skillsChanged)} onClick={() => void save()}>
            Lưu danh mục và kỹ năng
          </Button>
        </div>
      </div>
    </Card>
  )
}

function ThumbnailSection({ course }: { course: CourseView }) {
  const [busy, setBusy] = useState(false)
  const [err, setErr] = useState('')
  const write = useCmsWrite((b: object) => cmsWrites.patchCourse(course.id, b))
  const pick = async (f?: File) => {
    if (!f) return
    setErr('')
    setBusy(true)
    try {
      const img = await uploadImage(f)
      await write.mutateAsync({ thumbnailAssetId: img.id })
    } catch (e) {
      setErr(e instanceof Error ? e.message : writeMessage(e))
    } finally {
      setBusy(false)
    }
  }
  const clear = async () => {
    setErr('')
    try {
      await write.mutateAsync({ clearThumbnail: true })
    } catch (e) {
      setErr(writeMessage(e))
    }
  }
  return (
    <Card title="Ảnh bìa khóa học">
      <div className="flex flex-wrap items-center gap-4">
        {course.thumbnailUrl ? (
          <img src={course.thumbnailUrl} alt={course.title} className="h-24 w-40 rounded-[8px] border border-line object-cover" />
        ) : (
          <div className="grid h-24 w-40 place-items-center rounded-[8px] border border-dashed border-line bg-muted text-xs font-bold text-ink-muted">Chưa có ảnh bìa</div>
        )}
        <div className="flex flex-col items-start gap-2">
          <label className={`${buttonClass('secondary')} cursor-pointer ${busy ? 'pointer-events-none opacity-60' : ''}`}>
            {busy ? 'Đang tải...' : course.thumbnailUrl ? 'Đổi ảnh bìa' : 'Tải ảnh bìa'}
            <input type="file" accept="image/jpeg,image/png,image/gif" className="sr-only" onChange={(e) => { void pick(e.target.files?.[0]); e.target.value = '' }} />
          </label>
          {course.thumbnailUrl && (
            <Button variant="danger" disabled={write.isPending} onClick={() => void clear()}>
              Xóa ảnh bìa
            </Button>
          )}
        </div>
      </div>
      {err && <p role="alert" className="mt-2 font-bold text-danger-fg">{err}</p>}
    </Card>
  )
}

// FR-LMS-04 / FR-EXAM-02: loại khóa, học tuần tự, tỷ lệ xem bài, ngưỡng và số lần thi lại cuối khóa (PATCH course). Figma 482:17563.
export function CourseSettingsPage() {
  const { courseId = '' } = useParams()
  const q = useCourseTree(courseId)
  if (q.isPending) return <Loading />
  if (q.isError) return <RetryError error={q.error} onRetry={() => q.refetch()} />
  const { course } = q.data
  return (
    <div className="flex flex-col gap-4">
      <PageHeader
        breadcrumb={[{ label: 'Khóa học', to: COURSES }, { label: course.title, to: courseUrl(course.id) }, { label: 'Cấu hình' }]}
        title="Cấu hình học và kiểm tra"
        status={<StatusPill status={course.status} />}
        subtitle={course.title}
      />
      <ThumbnailSection course={course} />
      <ClassifySection course={course} />
      <SettingsForm course={course} />
    </div>
  )
}
