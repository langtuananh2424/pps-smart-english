import { zodResolver } from '@hookform/resolvers/zod'
import { useMemo, useRef, useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link, useNavigate, useParams } from 'react-router'
import { z } from 'zod'
import { applyApiError } from '../../../../auth/formErrors'
import { ApiError } from '../../../../lib/api'
import { PRACTICE_LEVELS, PRACTICE_SKILLS, type PracticeSkill } from '../../../exercises/practiceSets/skills'
import type { PracticeSetDetail } from '../../../exercises/practiceSets/types'
import { FieldText, inputCls, Loading, PageHead, RetryError, Section, WriteError } from '../../ui'
import { bankWrites, useCmsWrite, useCourses } from '../questions/api'
import { CMS, Crumb, pillOutline, pillPrimary, writeMessage } from '../ui'
import { practiceSetWrites, useCourseTrees, usePracticeSet } from './api'
import { CoverField, type Cover } from './CoverField'
import { TagSelect, type TagOption } from './TagSelect'

const schema = z.object({
  courseIds: z.array(z.number()).min(1, 'Chọn ít nhất một khóa học'),
  title: z.string().trim().min(1, 'Vui lòng nhập tên đề luyện tập').max(200, 'Tên đề tối đa 200 ký tự'),
  description: z.string().max(500, 'Mô tả tối đa 500 ký tự'),
  skill: z.string().min(1, 'Chọn kỹ năng'),
  topicIds: z.array(z.number()),
  level: z.string(),
  mode: z.enum(['PRACTICE', 'EXAM']),
  timeLimitMin: z.string().trim().regex(/^([1-9]\d*)?$/, 'Thời gian phải là số phút nguyên dương'),
  isTrial: z.boolean(),
})
type Values = z.infer<typeof schema>
const FIELDS = Object.keys(schema.shape)

const label = 'text-sm font-extrabold text-ink'
const hint = 'text-sm font-semibold text-ink-secondary'
const errCls = 'text-sm font-bold text-danger-fg'

// Lỗi field của backend dùng timeLimitSec; ô trên form tính bằng phút.
const remap = (e: unknown) =>
  e instanceof ApiError && e.details && typeof e.details === 'object' && 'timeLimitSec' in e.details
    ? new ApiError(e.status, e.code, e.message, { ...e.details, timeLimitMin: (e.details as Record<string, string>).timeLimitSec })
    : e

function SetForm({ detail }: { detail?: PracticeSetDetail }) {
  const navigate = useNavigate()
  const edit = !!detail
  const courses = useCourses().data?.data ?? []
  const form = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: {
      courseIds: detail?.courses.map((c) => c.id) ?? [],
      title: detail?.title ?? '',
      description: detail?.description ?? '',
      skill: detail?.skill ?? '',
      topicIds: detail?.topics.map((t) => t.id) ?? [],
      level: detail?.level ?? '',
      mode: detail?.mode ?? 'PRACTICE',
      timeLimitMin: detail?.timeLimitSec ? String(Math.ceil(detail.timeLimitSec / 60)) : '',
      isTrial: detail?.isTrial ?? false,
    },
  })
  const { errors } = form.formState
  const [courseIds, topicIds, skill] = form.watch(['courseIds', 'topicIds', 'skill'])
  const [cover, setCover] = useState<Cover>({ assetId: null, url: detail?.thumbnailUrl ?? null })
  const [notice, setNotice] = useState('')
  const [msg, setMsg] = useState('')
  const [saved, setSaved] = useState(false)
  const after = useRef<'draft' | 'questions'>('draft')
  const trees = useCourseTrees(courseIds)
  const courseOpts: TagOption[] = courses.map((c) => ({ value: c.id, label: c.title }))
  // Chủ đề theo Khóa › Cấp độ; chủ đề đã lưu mà cây chưa tải vẫn có tag nhờ detail.topics.
  const topicOpts: TagOption[] = courseIds.flatMap((cid, i) =>
    (trees[i]?.data?.levels ?? []).flatMap((l) => l.topics.map((t) => ({ value: t.topic.id, label: t.topic.title, group: `${courses.find((c) => c.id === cid)?.title ?? ''} › ${l.level.title}` }))),
  )
  detail?.topics.forEach((t) => { if (!topicOpts.some((o) => o.value === t.id)) topicOpts.push({ value: t.id, label: t.title }) })
  // Topic thuộc khóa nào: từ chi tiết đã lưu và cây đã tải.
  const owner = useMemo(() => {
    const m = new Map<number, number>(detail?.topics.map((t) => [t.id, t.courseId]) ?? [])
    courseIds.forEach((cid, i) => trees[i]?.data?.levels.forEach((l) => l.topics.forEach((t) => m.set(t.topic.id, cid))))
    return m
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [detail, courseIds, trees.map((t) => t.data).join()])

  const setCourses = (next: number[]) => {
    const keep = topicIds.filter((t) => !owner.has(t) || next.includes(owner.get(t)!))
    form.setValue('courseIds', next, { shouldDirty: true, shouldValidate: form.formState.isSubmitted })
    form.setValue('topicIds', keep, { shouldDirty: true })
    setNotice(keep.length < topicIds.length ? `Đã bỏ ${topicIds.length - keep.length} chủ đề không thuộc khóa đã chọn.` : '')
  }

  const toggle = useCmsWrite(() => bankWrites.setPublished(detail!.id, detail!.status !== 'PUBLISHED'))
  const save = form.handleSubmit(async (v) => {
    setMsg('')
    setSaved(false)
    // Ô trống: tạo mới thì bỏ; sửa thì chỉ gửi cờ clearX khi trường vốn có giá trị.
    const description = v.description.trim()
    const timeLimitSec = v.timeLimitMin ? Number(v.timeLimitMin) * 60 : undefined
    const body = {
      title: v.title.trim(),
      ...(description ? { description } : edit && detail.description ? { clearDescription: true } : {}),
      skill: v.skill,
      ...(v.level ? { level: v.level } : edit && detail.level ? { clearLevel: true } : {}),
      courseIds: v.courseIds,
      topicIds: v.topicIds,
      mode: v.mode,
      isTrial: v.isTrial,
      ...(timeLimitSec ? { timeLimitSec } : edit && detail.timeLimitSec ? { clearTimeLimit: true } : {}),
      ...(cover.assetId ? { thumbnailAssetId: cover.assetId } : edit && !cover.url && detail.thumbnailUrl ? { clearThumbnail: true } : {}),
    }
    try {
      const d = edit ? await practiceSetWrites.patch(detail.id, body) : await practiceSetWrites.create(body)
      if (after.current === 'questions') navigate(`${CMS}/ngan-hang/${d.id}`)
      else if (!edit) navigate(`${CMS}/luyen-tap/${d.id}`)
      else setSaved(true)
    } catch (e) {
      const own = e instanceof ApiError && e.status < 500 && e.status !== 401 && e.status !== 403
      setMsg(own ? applyApiError(remap(e), form.setError, FIELDS) : writeMessage(e))
    }
  })
  const submitAs = (k: typeof after.current) => () => { after.current = k }

  return (
    <form onSubmit={save} noValidate className="flex flex-col gap-4">
      <Section title="Thông tin đề">
        <div className="flex flex-col gap-2">
          <label htmlFor="ps-courses" className={label}>Khóa học</label>
          <TagSelect id="ps-courses" options={courseOpts} value={courseIds} onChange={setCourses} placeholder="Chọn khóa học…" />
          <p className={hint}>Chỉ học viên của các khóa này thấy đề.</p>
          {errors.courseIds && <p role="alert" className={errCls}>{errors.courseIds.message}</p>}
        </div>
        <div className="grid gap-4 md:grid-cols-[200px_1fr]">
          <CoverField skill={(skill || 'GRAMMAR') as PracticeSkill} value={cover} onChange={(c) => { setCover(c); setSaved(false) }} />
          <div className="flex flex-col gap-3">
            <FieldText id="ps-title" label="Tên đề luyện tập" reg={form.register('title')} error={errors.title} placeholder="Ví dụ: Câu bị động – cơ bản" />
            <div className="flex flex-col gap-2">
              <label htmlFor="ps-desc" className={label}>Mô tả ngắn (tùy chọn)</label>
              <textarea id="ps-desc" rows={2} className={`${inputCls} py-3`} {...form.register('description')} />
              {errors.description && <p role="alert" className={errCls}>{errors.description.message}</p>}
            </div>
          </div>
        </div>
        <div className="flex flex-col gap-2">
          <span className={label}>Kỹ năng</span>
          <div role="radiogroup" aria-label="Kỹ năng" className="flex flex-wrap gap-2">
            {PRACTICE_SKILLS.map(([k, l]) => (
              <button key={k} type="button" role="radio" aria-checked={skill === k} onClick={() => form.setValue('skill', k, { shouldDirty: true, shouldValidate: true })}
                className={`min-h-9 rounded-full border px-3 text-sm font-extrabold text-ink ${skill === k ? 'border-brand-strong bg-subtle' : 'border-line-input bg-input'}`}>
                {l}
              </button>
            ))}
          </div>
          {errors.skill && <p role="alert" className={errCls}>{errors.skill.message}</p>}
        </div>
        <div className="flex flex-col gap-2">
          <label htmlFor="ps-topics" className={label}>Chủ đề liên quan</label>
          <TagSelect id="ps-topics" options={topicOpts} value={topicIds} onChange={(v) => form.setValue('topicIds', v, { shouldDirty: true })}
            disabled={!courseIds.length} placeholder={courseIds.length ? 'Chọn chủ đề…' : 'Chọn khóa học trước để hiện danh sách chủ đề.'} />
          <p className={hint}>Bỏ trống: dùng chung cho cả khóa.</p>
          {notice && <p role="status" className="text-sm font-bold text-brand-strong">{notice}</p>}
          {errors.topicIds && <p role="alert" className={errCls}>{errors.topicIds.message}</p>}
        </div>
        <div className="grid gap-3 md:grid-cols-4">
          <div className="flex flex-col gap-2">
            <label htmlFor="ps-level" className={label}>Trình độ (tùy chọn)</label>
            <select id="ps-level" className={inputCls} {...form.register('level')}>
              <option value="">Không chọn</option>
              {PRACTICE_LEVELS.map((l) => <option key={l} value={l}>{l}</option>)}
            </select>
            {errors.level && <p role="alert" className={errCls}>{errors.level.message}</p>}
          </div>
          <div className="flex flex-col gap-2">
            <label htmlFor="ps-mode" className={label}>Chế độ</label>
            <select id="ps-mode" className={inputCls} {...form.register('mode')}>
              <option value="PRACTICE">Luyện tập</option>
              <option value="EXAM">Thi thử</option>
            </select>
            {errors.mode && <p role="alert" className={errCls}>{errors.mode.message}</p>}
          </div>
          <FieldText id="ps-time" label="Thời gian làm bài (phút, tùy chọn)" reg={form.register('timeLimitMin')} error={errors.timeLimitMin} placeholder="Không giới hạn" />
          <label className="flex min-h-[52px] items-center gap-2 self-end font-extrabold text-ink">
            <input type="checkbox" className="size-5" {...form.register('isTrial')} />
            Cho học thử
          </label>
        </div>
      </Section>
      {msg && <p role="alert" className={errCls}>{msg}</p>}
      {saved && <p role="status" className="font-bold text-success-fg">Đã lưu.</p>}
      <div className="flex flex-wrap gap-3">
        <button type="submit" onClick={submitAs('draft')} disabled={form.formState.isSubmitting} className={pillOutline}>
          {detail?.status === 'PUBLISHED' ? 'Lưu' : 'Lưu nháp'}
        </button>
        <button type="submit" onClick={submitAs('questions')} disabled={form.formState.isSubmitting} className={pillPrimary}>
          Lưu và soạn câu hỏi →
        </button>
        {edit && (
          <button type="button" disabled={toggle.isPending} onClick={() => toggle.mutate()} className={pillOutline}>
            {detail.status === 'PUBLISHED' ? 'Ngừng xuất bản' : 'Xuất bản đề'}
          </button>
        )}
      </div>
      {toggle.isError && <WriteError error={toggle.error} />}
    </form>
  )
}

// Tạo/sửa đề luyện tập (#113): thuộc tính ở đây, câu hỏi soạn ở màn ngân hàng.
export function PracticeSetFormPage() {
  const { id = '' } = useParams()
  const q = usePracticeSet(id)
  return (
    <div className="flex flex-col gap-4">
      <Crumb to={`${CMS}/luyen-tap`}>← Về đề luyện tập</Crumb>
      <PageHead title={id ? 'Sửa đề luyện tập' : 'Tạo đề luyện tập'} />
      {id && q.isPending && <Loading />}
      {id && q.isError && <RetryError error={q.error} onRetry={() => q.refetch()} />}
      {!id && <SetForm />}
      {id && q.isSuccess && <SetForm key={q.data.id} detail={q.data} />}
    </div>
  )
}
