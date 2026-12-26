import type { FieldErrors, UseFormRegister } from 'react-hook-form'
import { z } from 'zod'
import { Textarea } from '../../../components/staff'
import { FieldText } from '../ui'
import { staffLabelCls } from './ui'

// Thông tin khóa dùng chung cho trang tạo và cửa sổ sửa (FR-ADM-01).
export const courseInfoSchema = z.object({
  title: z.string().trim().min(1, 'Vui lòng nhập tên khóa học').max(200, 'Tên tối đa 200 ký tự'),
  description: z.string().max(4000, 'Mô tả tối đa 4000 ký tự'),
  targetType: z.string().trim().max(30, 'Tối đa 30 ký tự'),
})
export type CourseInfo = z.infer<typeof courseInfoSchema>

type Props = { register: UseFormRegister<CourseInfo>; errors: FieldErrors<CourseInfo> }

export const CourseTitleField = ({ register, errors }: Props) => (
  <FieldText id="title" label="Tên khóa học *" reg={register('title')} error={errors.title} placeholder="Nhập tên khóa học" />
)

export const CourseDetailFields = ({ register, errors }: Props) => (
  <>
    <FieldText id="targetType" label="Mục tiêu học (không bắt buộc)" reg={register('targetType')} error={errors.targetType} placeholder="Nhập mục tiêu học" />
    <div className="flex flex-col gap-1.5">
      <label htmlFor="description" className={staffLabelCls}>
        Mô tả (không bắt buộc)
      </label>
      <Textarea id="description" rows={3} placeholder="Giới thiệu ngắn về khóa học" {...register('description')} />
      {errors.description && (
        <p role="alert" className="text-xs font-bold text-danger-fg">
          {errors.description.message}
        </p>
      )}
    </div>
  </>
)
