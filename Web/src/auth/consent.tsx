import { useFormContext } from 'react-hook-form'
import { Link } from 'react-router'
import { z } from 'zod'
import calendar from '../assets/icons/calendar.svg'
import type { FieldValues, UseFormSetError } from 'react-hook-form'
import { ApiError } from '../lib/api'
import { FieldError } from './AuthShell'
import { applyApiError } from './formErrors'
import { TextField } from './TextField'

// Ngày sinh + chấp thuận khi tạo tài khoản (FR-AUTH-01, D-114, D-129). Quy tắc khớp ConsentPolicy ở backend.
const ADULT_AGE = 18
const MAX_AGE = 120
// Nội dung điều khoản chờ pháp chế: trang giữ chỗ /dieu-khoan.
const TERMS_PATH = '/dieu-khoan'

export const consentFields = {
  dateOfBirth: z.string().min(1, 'Vui lòng nhập ngày sinh'),
  termsAccepted: z.boolean(),
  guardianConsent: z.boolean(),
}
export const consentSchema = z.object(consentFields)
export type ConsentValues = z.infer<typeof consentSchema>

// Ngày theo giờ VN như backend (ConsentPolicy), không theo múi giờ máy; en-CA cho dạng YYYY-MM-DD.
const vnDate = new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Ho_Chi_Minh' })
export const todayIso = () => vnDate.format(new Date())

// Trả lỗi ngày sinh, hoặc tuổi khi hợp lệ. Chuỗi rỗng để min(1) báo.
export function parseDob(iso: string): { error: string } | { age: number } | null {
  if (!iso) return null
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(iso)
  const bad = { error: 'Ngày sinh không hợp lệ' }
  if (!m) return bad
  const [y, mo, d] = [+m[1], +m[2], +m[3]]
  const date = new Date(y, mo - 1, d)
  if (date.getFullYear() !== y || date.getMonth() !== mo - 1 || date.getDate() !== d) return bad
  const today = todayIso()
  if (iso > today) return { error: 'Ngày sinh không thể ở tương lai' }
  const [ty, tm, td] = today.split('-').map(Number)
  const age = ty - y - (tm < mo || (tm === mo && td < d) ? 1 : 0)
  return age > MAX_AGE ? bad : { age }
}

export const isMinor = (iso: string) => {
  const p = parseDob(iso)
  return !!p && 'age' in p && p.age < ADULT_AGE
}

// Dùng trong .superRefine của form có consentFields.
export function checkConsent(v: ConsentValues, ctx: z.RefinementCtx) {
  const p = parseDob(v.dateOfBirth)
  if (!p) return
  if ('error' in p) return ctx.addIssue({ code: 'custom', path: ['dateOfBirth'], message: p.error })
  if (p.age < ADULT_AGE && !v.guardianConsent)
    ctx.addIssue({ code: 'custom', path: ['guardianConsent'], message: 'Cần phụ huynh đồng ý điều khoản dành cho người dưới 18 tuổi' })
  if (p.age >= ADULT_AGE && !v.termsAccepted) ctx.addIssue({ code: 'custom', path: ['termsAccepted'], message: 'Cần đồng ý điều khoản sử dụng' })
}

// Phần body gửi backend: chỉ gửi tick đúng nhóm tuổi.
export const consentPayload = (v: ConsentValues) =>
  isMinor(v.dateOfBirth)
    ? { dateOfBirth: v.dateOfBirth, guardianConsent: true }
    : { dateOfBirth: v.dateOfBirth, termsAccepted: true }

// Lỗi backend gắn vào ô đang hiển thị; lỗi rơi vào tick của nhóm tuổi kia (web và backend lệch ngày) thì hiện thành lỗi chung.
export function consentApiError<T extends FieldValues>(e: unknown, setError: UseFormSetError<T>, dob: string, others: readonly string[] = []): string {
  const hidden = isMinor(dob) ? 'termsAccepted' : 'guardianConsent'
  const shown = [...others, 'dateOfBirth', isMinor(dob) ? 'guardianConsent' : 'termsAccepted']
  const msg = applyApiError(e, setError, shown)
  const stray = e instanceof ApiError && (e.details as Record<string, unknown> | undefined)?.[hidden]
  return msg && typeof stray === 'string' ? stray : msg
}

const termsLink = (minor: boolean) => (
  <Link
    to={minor ? `${TERMS_PATH}?nhom=duoi-18` : TERMS_PATH}
    target="_blank"
    className="inline-flex min-h-11 items-center font-black text-brand-strong underline"
  >
    {minor ? 'Đọc điều khoản dành cho người dưới 18 tuổi' : 'Điều khoản sử dụng'}
  </Link>
)

// Cần FormProvider bao ngoài, form chứa consentFields.
export function ConsentFields({ idPrefix = '' }: { idPrefix?: string }) {
  const { register, watch, formState: { errors } } = useFormContext<ConsentValues>()
  const minor = isMinor(watch('dateOfBirth') ?? '')
  const tick = minor ? 'guardianConsent' : 'termsAccepted'
  const tickError = errors[tick]?.message
  const tickId = `${idPrefix}${tick}` // tránh trùng id khi bước Google mở đè form đăng ký
  return (
    <>
      <TextField
        id={`${idPrefix}dateOfBirth`}
        label="Ngày sinh"
        icon={calendar}
        type="date"
        autoComplete="bday"
        max={todayIso()}
        error={errors.dateOfBirth?.message}
        {...register('dateOfBirth')}
      />
      {minor && (
        <div className="rounded-sm bg-reward-bg px-4 py-3 text-reward-fg">
          <p className="font-black">Dành cho người dưới 18 tuổi</p>
          <p className="text-sm font-semibold">Cần phụ huynh chấp thuận bộ điều khoản dành cho người dưới 18 tuổi.</p>
        </div>
      )}
      <div className="flex flex-col gap-1">
        <label htmlFor={tickId} className="flex min-h-11 cursor-pointer items-start gap-3 text-[15px] font-bold text-ink-secondary">
          <input
            key={tick}
            id={tickId}
            type="checkbox"
            aria-invalid={!!tickError}
            aria-describedby={tickError ? `${tickId}-err` : undefined}
            className="mt-0.5 size-6 shrink-0 accent-brand"
            {...register(tick)}
          />
          {minor ? 'Tôi là phụ huynh và đồng ý với bộ điều khoản dành cho người dưới 18 tuổi' : 'Tôi đồng ý với điều khoản sử dụng'}
        </label>
        {tickError && <FieldError id={`${tickId}-err`} text={tickError} />}
        {termsLink(minor)}
      </div>
    </>
  )
}
