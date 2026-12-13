import type { UseFormReturn } from 'react-hook-form'
import { z } from 'zod'
import { todayIso } from '../../../auth/consent'
import { Card } from '../../../components/staff'
import { useOpenClasses } from '../api'
import { Field, fieldLabel, isFull } from '../ui'
import type { CourseOption } from './api'

// Hạn học: sau hôm nay (giờ VN), tối đa 5 năm; khớp ProvisionPlanner ở backend.
const inFiveYears = () => {
  const [y, m, d] = todayIso().split('-')
  return `${Number(y) + 5}-${m}-${d}`
}

export const settingsSchema = z.object({
  courseId: z.string().min(1, 'Chọn khóa học'),
  accessUntil: z
    .string()
    .min(1, 'Chọn hạn học')
    .refine((v) => v > todayIso(), 'Hạn học phải sau hôm nay')
    .refine((v) => v <= inFiveYears(), 'Hạn học tối đa 5 năm kể từ hôm nay'),
  classId: z.string(),
  delivery: z.enum(['INVITE', 'TEMP_PASSWORD']),
  mode: z.enum(['ALL_OR_NOTHING', 'SKIP_INVALID']),
  reissuePending: z.boolean(),
})
export type Settings = z.infer<typeof settingsSchema>
export const defaultSettings: Settings = { courseId: '', accessUntil: '', classId: '', delivery: 'INVITE', mode: 'ALL_OR_NOTHING', reissuePending: false }

const DELIVERY = [
  ['INVITE', 'Gửi email mời (khuyên dùng)', 'Học viên nhận link tự đặt mật khẩu, hiệu lực 7 ngày, dùng một lần.'],
  ['TEMP_PASSWORD', 'Cấp mật khẩu tạm', 'Mật khẩu hiện một lần sau khi tạo để bạn phát cho học viên; hết hạn sau 14 ngày nếu chưa đổi.'],
] as const
const MODE = [
  ['ALL_OR_NOTHING', 'Chỉ ghi khi mọi dòng hợp lệ'],
  ['SKIP_INVALID', 'Bỏ qua dòng lỗi, ghi các dòng hợp lệ'],
] as const

const choice =
  'flex min-h-11 cursor-pointer items-start gap-2 rounded-[8px] border border-line-input px-3 py-2 text-[13px] has-[:checked]:border-brand has-[:checked]:bg-subtle'

interface Props {
  form: UseFormReturn<Settings>
  courses: CourseOption[]
  canPlace: boolean // xếp lớp cần thêm quyền class.manage
}

export function SettingsFields({ form, courses, canPlace }: Props) {
  const { register, watch, setValue, formState: { errors } } = form
  const courseId = watch('courseId')
  const course = courses.find((c) => String(c.id) === courseId)
  const classBased = course?.deliveryMode === 'CLASS_BASED'
  const courseReg = register('courseId', { onChange: () => setValue('classId', '') })
  return (
    <Card title="1. Khóa học và cách cấp tài khoản">
      <div className="flex flex-col gap-4">
        <div className="grid gap-4 md:grid-cols-2">
          <Field id="pv-course" label="Khóa học" reg={courseReg} error={errors.courseId}>
            <option value="">Chọn khóa học</option>
            {courses.map((c) => (
              <option key={c.id} value={c.id}>
                {c.title} ({c.deliveryMode === 'CLASS_BASED' ? 'có lớp' : 'tự học'})
              </option>
            ))}
          </Field>
          <Field id="pv-until" label="Học đến hết ngày" type="date" reg={register('accessUntil')} error={errors.accessUntil} />
        </div>
        {classBased && (canPlace ? <ClassPick courseId={courseId} form={form} /> : <p className="text-[13px] text-ink-secondary">Bạn chưa có quyền quản lý lớp nên chỉ cấp được khóa; giáo vụ xếp lớp sau.</p>)}
        <fieldset className="flex flex-col gap-2">
          <legend className={`${fieldLabel} mb-1.5`}>Cách giao thông tin đăng nhập</legend>
          <div className="grid gap-2 md:grid-cols-2">
            {DELIVERY.map(([v, l, d]) => (
              <label key={v} className={choice}>
                <input type="radio" value={v} className="mt-0.5 accent-brand" {...register('delivery')} />
                <span>
                  <span className="block font-bold">{l}</span>
                  <span className="text-xs text-ink-secondary">{d}</span>
                </span>
              </label>
            ))}
          </div>
        </fieldset>
        <fieldset className="flex flex-col gap-2">
          <legend className={`${fieldLabel} mb-1.5`}>Khi danh sách có dòng lỗi</legend>
          <div className="grid gap-2 md:grid-cols-2">
            {MODE.map(([v, l]) => (
              <label key={v} className={`${choice} items-center font-bold`}>
                <input type="radio" value={v} className="accent-brand" {...register('mode')} />
                {l}
              </label>
            ))}
          </div>
        </fieldset>
        <label className="flex min-h-11 cursor-pointer items-start gap-2 text-[13px]">
          <input type="checkbox" className="mt-0.5 size-4 accent-brand" {...register('reissuePending')} />
          <span>
            <span className="block font-bold">Cấp lại thông tin đăng nhập</span>
            <span className="text-xs text-ink-secondary">Cho học viên đã được cấp nhưng chưa thiết lập tài khoản. Link mời hoặc mật khẩu tạm cũ sẽ mất hiệu lực.</span>
          </span>
        </label>
      </div>
    </Card>
  )
}

// Lớp đang mở của khóa; lớp đầy vẫn hiện để biết nhưng không chọn được.
function ClassPick({ courseId, form }: { courseId: string; form: UseFormReturn<Settings> }) {
  const q = useOpenClasses(courseId)
  const list = q.data?.pages.flatMap((p) => p.data) ?? []
  const { register, formState: { errors } } = form
  return (
    <div className="flex flex-col gap-1.5">
      <Field id="pv-class" label="Xếp vào lớp (không bắt buộc)" reg={register('classId')} error={errors.classId}>
        <option value="">Chưa xếp lớp</option>
        {list.map((c) => (
          <option key={c.id} value={c.id} disabled={isFull(c)}>
            {c.name} · {c.activeMembers}/{c.capacity}
            {isFull(c) ? ' · đầy sĩ số' : ''}
          </option>
        ))}
      </Field>
      {q.isPending && <p className="text-xs text-ink-secondary">Đang tải danh sách lớp...</p>}
      {q.isError && (
        <p role="alert" className="text-xs font-bold text-danger-fg">
          Chưa tải được danh sách lớp.{' '}
          <button type="button" className="underline" onClick={() => q.refetch()}>
            Thử lại
          </button>
        </p>
      )}
      {q.data && list.length === 0 && <p className="text-xs text-ink-secondary">Khóa này chưa có lớp đang mở. Bạn vẫn cấp được khóa và xếp lớp sau.</p>}
    </div>
  )
}
