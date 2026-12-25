import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link } from 'react-router'
import { z } from 'zod'
import { TextField } from '../../auth/TextField'
import { ApiError } from '../../lib/api'
import { pillNeutral, pillPrimary } from '../practice/questions/ui'
import { resumeByCode } from './api'
import { contactSchema } from './contact'
import { inlineMessage } from './errors'
import { panelCard } from './Shell'
import type { AttemptRef } from './types'

const schema = z.object({
  phone: contactSchema.shape.phone,
  code: z.string().transform((v) => v.replace(/[\s-]/g, '').toUpperCase()).refine((v) => v.length > 0 && v.length <= 8, 'Mã dự thi tối đa 8 ký tự'),
})
type Values = z.infer<typeof schema>

function message(e: unknown) {
  if (e instanceof ApiError && e.code === 'placement_code_invalid') return 'Số điện thoại hoặc mã không đúng.'
  if (e instanceof ApiError && e.status === 429) return 'Bạn đã thử quá nhiều lần, hãy thử lại sau.'
  return inlineMessage(e)
}

// ?vao-thi=1: vào lại bài bằng số điện thoại và mã dự thi.
export function ResumeForm({ onResumed, onBack }: { onResumed: (ref: AttemptRef) => void; onBack: () => void }) {
  const [error, setError] = useState<string | null>(null)
  const [needLogin, setNeedLogin] = useState(false)
  const { register, handleSubmit, formState: { errors, isSubmitting } } = useForm<Values>({ resolver: zodResolver(schema), defaultValues: { phone: '', code: '' } })
  const submit = handleSubmit(async ({ phone, code }) => {
    setError(null)
    setNeedLogin(false)
    try {
      onResumed(await resumeByCode(phone, code))
    } catch (e) {
      if (e instanceof ApiError && e.code === 'placement_login_required') setNeedLogin(true)
      else setError(message(e))
    }
  })
  return (
    <section className={panelCard}>
      <h1 className="text-2xl font-black text-ink">Vào thi bằng mã</h1>
      <form noValidate onSubmit={submit} className="flex w-full flex-col gap-4">
        <div className="flex flex-col gap-4 text-left">
          <TextField id="pl-r-phone" label="Số điện thoại" type="tel" inputMode="tel" autoComplete="off" maxLength={20} error={errors.phone?.message} {...register('phone')} />
          <TextField id="pl-r-code" label="Mã dự thi" autoComplete="off" autoCapitalize="characters" spellCheck={false} maxLength={20} error={errors.code?.message} {...register('code')} />
        </div>
        {error && <p role="alert" className="text-sm font-bold text-danger">{error}</p>}
        {needLogin && (
          <p role="alert" className="text-sm font-bold text-danger">
            Bài này thuộc một tài khoản.{' '}
            <Link to="/dang-nhap?next=%2Fkiem-tra-dau-vao" className="font-extrabold text-brand-strong underline">Đăng nhập để vào thi</Link>
          </p>
        )}
        <div className="flex flex-wrap justify-center gap-3">
          <button type="submit" disabled={isSubmitting} className={pillPrimary}>{isSubmitting ? 'Đang kiểm tra…' : 'Vào thi'}</button>
          <button type="button" onClick={onBack} className={pillNeutral}>Quay lại</button>
        </div>
      </form>
    </section>
  )
}
