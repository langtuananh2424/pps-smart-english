import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { applyApiError } from '../../auth/formErrors'
import { btnPrimary, inputCls, labelCls, PageHead, Section } from '../admin/ui'
import { Gate } from '../teaching/ui'
import { useCourses, useSaveThresholds, useThresholds, type Thresholds } from './api'
import { BackLink, Field, GV } from './ui'

const int = (min: number, max: number, label: string) =>
  z.string().regex(/^\d+$/, 'Nhập số nguyên không âm').refine((s) => Number(s) >= min && Number(s) <= max, `${label} từ ${min} đến ${max}`)
const schema = z.object({
  overdueAssignments: int(1, 1000, 'Giá trị'),
  absences: int(1, 1000, 'Giá trị'),
  unitsBehind: int(1, 1000, 'Giá trị'),
  minAvgPercent: int(0, 100, 'Giá trị'),
})
type Values = z.infer<typeof schema>
const FIELDS = Object.keys(schema.shape)

// FR-CLS-05, D-180 mục 3, Figma gv-lag: ngưỡng theo khóa, đơn vị như bảng tiến độ.
export function LagPage() {
  const [courseId, setCourseId] = useState(0)
  const courses = useCourses()
  const q = useThresholds(courseId)
  return (
    <>
      <BackLink to={`${GV}/lop`}>Về danh sách lớp</BackLink>
      <PageHead kicker="Giáo vụ" title="Ngưỡng theo dõi học viên" sub="Giá trị áp dụng cho khóa đang chọn." />
      <div className="flex flex-col gap-2 md:max-w-sm">
        <label htmlFor="lag-course" className={labelCls}>
          Khóa học
        </label>
        <select id="lag-course" className={inputCls} value={courseId} onChange={(e) => setCourseId(Number(e.target.value))}>
          <option value={0}>Chọn khóa</option>
          {courses.data?.map((c) => (
            <option key={c.id} value={c.id}>
              {c.title}
            </option>
          ))}
        </select>
      </div>
      {courseId > 0 && <Gate q={q}>{(t) => <LagForm key={courseId} courseId={courseId} initial={t} />}</Gate>}
    </>
  )
}

function LagForm({ courseId, initial }: { courseId: number; initial: Thresholds }) {
  const save = useSaveThresholds(courseId)
  const [msg, setMsg] = useState('')
  const [saved, setSaved] = useState(false)
  const { register, handleSubmit, setError, formState: { errors } } = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: Object.fromEntries(Object.entries(initial).map(([k, v]) => [k, String(v)])) as Values,
  })
  const submit = handleSubmit((v) => {
    setMsg('')
    setSaved(false)
    save.mutate(
      { overdueAssignments: Number(v.overdueAssignments), absences: Number(v.absences), unitsBehind: Number(v.unitsBehind), minAvgPercent: Number(v.minAvgPercent) },
      { onSuccess: () => setSaved(true), onError: (e) => setMsg(applyApiError(e, setError, FIELDS)) },
    )
  })
  return (
    <form onSubmit={submit} noValidate className="flex flex-col gap-5">
      <Section title="Chuyên cần và hạn nộp">
        <div className="grid gap-4 md:grid-cols-2">
          <Field id="overdueAssignments" type="number" label="Số bài quá hạn chưa nộp" reg={register('overdueAssignments')} error={errors.overdueAssignments} />
          <Field id="absences" type="number" label="Số buổi vắng" reg={register('absences')} error={errors.absences} />
        </div>
      </Section>
      <Section title="Tiến độ và kết quả">
        <div className="grid gap-4 md:grid-cols-2">
          <Field id="unitsBehind" type="number" label="Số unit chậm hơn lớp" reg={register('unitsBehind')} error={errors.unitsBehind} />
          <Field id="minAvgPercent" type="number" label="Điểm TB dưới (%)" reg={register('minAvgPercent')} error={errors.minAvgPercent} />
        </div>
      </Section>
      {msg && (
        <p role="alert" className="font-bold text-danger-fg">
          {msg}
        </p>
      )}
      {saved && (
        <p role="status" className="font-bold text-brand-strong">
          Đã lưu ngưỡng.
        </p>
      )}
      <button type="submit" disabled={save.isPending} className={`${btnPrimary} self-start`}>
        Lưu ngưỡng
      </button>
    </form>
  )
}
