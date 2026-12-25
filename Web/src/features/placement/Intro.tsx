import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { Link } from 'react-router'
import cam from '../../assets/exercises/cam-kinh-lup.webp'
import { applyApiError } from '../../auth/formErrors'
import { TextField } from '../../auth/TextField'
import type { ApiError } from '../../lib/api'
import { chip, chipTone } from '../lectures/ui'
import { pillNeutral, pillPrimary } from '../practice/questions/ui'
import { contactSchema } from './contact'
import { SKILL_LABEL } from './labels'
import { panelCard } from './Shell'
import type { Contact, PlacementTest } from './types'

interface Props {
  isGuest: boolean
  test: PlacementTest
  contact: Contact // điền sẵn
  retake: boolean // đã có kết quả cũ: nút đổi thành "Làm lại"
  starting: boolean
  error: string | null
  onStart: (contact: Contact) => Promise<ApiError | void> // trả lỗi nhập của máy chủ
  writingSec?: number // chỉ lượt bằng link có phần Viết
  byLink?: boolean
}

export function PlacementUnavailable() {
  return (
    <section role="alert" className={panelCard}>
      <h1 className="text-2xl font-black text-ink">Chưa có đề kiểm tra</h1>
      <p className="font-semibold text-ink-secondary">Đề kiểm tra đầu vào chưa được mở. Bạn vui lòng quay lại sau.</p>
      <Link to="/khoa-hoc" className={pillNeutral}>Xem các khóa học</Link>
    </section>
  )
}

export const timeLabel = (sec: number) => sec % 60 === 0 ? `${sec / 60} phút` : `${sec} giây`

export function Intro({ isGuest, test, contact, retake, starting, error, onStart, writingSec, byLink }: Props) {
  const skills = Object.entries(SKILL_LABEL)
    .filter(([skill]) => skill !== 'WRITING' && (test.questionsBySkill[skill] ?? 0) > 0)
    .map(([, label]) => label).join(' · ')
  const { register, handleSubmit, setError, formState: { errors } } = useForm<Contact>({ resolver: zodResolver(contactSchema), defaultValues: contact })
  const submit = handleSubmit(async (values) => {
    const failed = await onStart(values)
    if (failed) applyApiError(failed, setError, ['fullName', 'phone'])
  })

  return (
    <section className={panelCard}>
      <img src={cam} alt="" width={96} height={96} />
      <h1 className="w-full break-words text-2xl font-black leading-[30px] text-ink">{test.title}</h1>
      <p className="font-semibold text-ink-secondary">{test.kind !== 'IELTS' ? 'Làm bài để kiểm tra kiến thức hiện tại.' : isGuest ? 'Làm bài ngắn để biết band hiện tại.' : 'Làm bài ngắn để biết band hiện tại và nhận gợi ý khóa học phù hợp.'}</p>
      <ul className="flex flex-wrap justify-center gap-2">
        {skills && <li className={`${chip} ${chipTone.plain}`}>{skills}</li>}
        <li className={`${chip} ${chipTone.plain}`}>{test.questionCount} câu</li>
        <li className={`${chip} ${chipTone.plain}`}>{timeLabel(test.timeLimitSec)}</li>
        <li className={`${chip} ${chipTone.plain}`}>Không tạm dừng được</li>
      </ul>
      {writingSec != null && <p className="text-sm font-bold text-ink">Phần Viết thi theo ca, {timeLabel(writingSec)}.</p>}
      <form noValidate onSubmit={submit} className="flex w-full flex-col gap-4">
        <div className="flex flex-col gap-4 text-left">
          {/* autoComplete tắt: máy dùng chung không gợi ý số của người trước */}
          <TextField id="pl-name" label="Họ và tên" autoComplete="off" maxLength={200} error={errors.fullName?.message} {...register('fullName')} />
          <TextField id="pl-phone" label="Số điện thoại" type="tel" inputMode="tel" autoComplete="off" maxLength={20} error={errors.phone?.message} {...register('phone')} />
        </div>
        <p className="text-sm font-semibold text-ink-secondary">
          Trung tâm dùng thông tin này để lưu kết quả và liên hệ với bạn.{' '}
          <Link to="/dieu-khoan" target="_blank" rel="noreferrer" className="whitespace-nowrap font-extrabold text-brand-strong underline">Điều khoản</Link>
        </p>
        {error && <p role="alert" className="text-sm font-bold text-danger">{error}</p>}
        <div className="mt-2 flex flex-wrap justify-center gap-3">
          <button type="submit" disabled={starting} className={pillPrimary}>
            {starting ? 'Đang bắt đầu…' : retake ? 'Làm lại' : 'Bắt đầu'}
          </button>
          <Link to="/khoa-hoc" className={pillNeutral}>Để sau</Link>
        </div>
      </form>
      {isGuest && !byLink && (
        <Link to="/kiem-tra-dau-vao?vao-thi=1" className="text-sm font-extrabold text-brand-strong underline">Đã có mã dự thi?</Link>
      )}
    </section>
  )
}
