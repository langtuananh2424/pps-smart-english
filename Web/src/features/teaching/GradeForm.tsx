import { zodResolver } from '@hookform/resolvers/zod'
import { useMemo, useState } from 'react'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { ApiError } from '../../lib/api'
import { Button, Card, Field, Textarea } from '../../components/staff'
import { WriteError } from '../admin/ui'
import { LeaveGuard } from '../practice/LeaveGuard'
import { useGrade } from './api'
import { Labeled } from './ui'

// Điểm: không âm, tối đa 2 chữ số thập phân, không quá thang; Nói theo bước 0,5 (D-170). Chấp nhận dấu phẩy.
export function gradeSchema(max: number | null, speaking: boolean) {
  return z
    .object({ score: z.string().trim(), comment: z.string().max(4000, 'Nhận xét tối đa 4000 ký tự') })
    .superRefine((v, ctx) => {
      const issue = (path: 'score' | 'comment', message: string) => ctx.addIssue({ code: 'custom', path: [path], message })
      const raw = v.score.replace(',', '.')
      if (!raw && !v.comment.trim()) return issue('score', 'Nhập điểm mới hoặc nhận xét')
      if (!raw) return
      const n = Number(raw)
      if (!/^\d+(\.\d{1,2})?$/.test(raw)) return issue('score', 'Điểm là số không âm, tối đa 2 chữ số thập phân')
      const cap = max ?? (speaking ? 9 : null) // thang Nói 0 đến 9 (D-170)
      if (cap != null && n > cap) return issue('score', `Điểm tối đa ${cap}`)
      if (speaking && (n * 2) % 1 !== 0) issue('score', 'Điểm Nói theo bước 0,5')
    })
}

// Form "Chấm của giáo viên" (Figma 480:14071); readOnly khi bài đã hủy (D-169).
export function GradeForm({ classId, id, attemptId, max, speaking, readOnly, onCancelled }: {
  classId: number; id: number; attemptId: number; max: number | null; speaking: boolean; readOnly: boolean; onCancelled: () => void
}) {
  const grade = useGrade(classId, id, attemptId)
  const schema = useMemo(() => gradeSchema(max, speaking), [max, speaking])
  const form = useForm<z.infer<typeof schema>>({ resolver: zodResolver(schema), defaultValues: { score: '', comment: '' } })
  const [saved, setSaved] = useState(false)
  const { errors, isDirty } = form.formState
  const e = grade.error
  const submit = form.handleSubmit((v) => {
    setSaved(false)
    const raw = v.score.replace(',', '.')
    grade.mutate(
      { score: raw ? Number(raw) : undefined, comment: v.comment.trim() || undefined },
      {
        onSuccess: () => { form.reset(); setSaved(true) },
        onError: (err) => err instanceof ApiError && err.code === 'assignment_cancelled' && onCancelled(),
      },
    )
  })
  if (readOnly) return <Card title="Chấm của giáo viên"><p role="status" className="text-[13px] text-ink-secondary">Bài giao đã hủy nên chỉ xem, không chấm thêm được.</p></Card>
  return (
    <form onSubmit={submit} noValidate className="flex flex-col gap-3">
      <Card title="Chấm của giáo viên" action={<Button type="submit" variant="primary" disabled={grade.isPending}>Lưu nhận xét</Button>}>
        <div className="flex flex-col gap-3">
          <Labeled id="g-score" label="Điểm mới" error={errors.score?.message}>
            <Field id="g-score" aria-invalid={!!errors.score} aria-describedby={errors.score ? 'g-score-err' : undefined} placeholder={max ? `Thang ${max}${speaking ? ', bước 0,5' : ''}` : 'Theo thang chương trình'} {...form.register('score')} />
          </Labeled>
          <Labeled id="g-comment" label="Nhận xét" error={errors.comment?.message}>
            <Textarea id="g-comment" rows={4} aria-invalid={!!errors.comment} placeholder="Nhập nhận xét" {...form.register('comment')} />
          </Labeled>
        </div>
      </Card>
      {e && (e instanceof ApiError && e.code === 'grade_not_supported'
        ? <p role="alert" className="font-bold text-danger-fg">Bài giao Luyện ép không có điểm nên không sửa điểm được.</p>
        : e instanceof ApiError && e.code === 'assignment_cancelled' ? null : <WriteError error={e} />)}
      <LeaveGuard active={isDirty && !grade.isPending} title="Rời trang khi chưa lưu?" note="Điểm và nhận xét chưa lưu sẽ mất." />
      {saved && <p role="status" className="font-bold text-success-fg">Đã lưu nhận xét.</p>}
    </form>
  )
}
