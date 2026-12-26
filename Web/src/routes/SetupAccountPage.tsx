import { zodResolver } from '@hookform/resolvers/zod'
import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { FormProvider, useForm } from 'react-hook-form'
import { Link, Navigate, useNavigate, useSearchParams } from 'react-router'
import { z } from 'zod'
import arrow from '../assets/icons/arrow-right.svg'
import lock from '../assets/icons/lock.svg'
import { useAuth } from '../auth/AuthContext'
import { AuthHeading, AuthShell, cardClass, primaryBtn, ServerError } from '../auth/AuthShell'
import { checkConsent, consentApiError, ConsentFields, consentFields, consentPayload } from '../auth/consent'
import { NETWORK_ERROR } from '../auth/formErrors'
import { FullScreenLoading, SETUP_PATH } from '../auth/guards'
import { PasswordStrength } from '../auth/PasswordStrength'
import { passwordSchema } from '../auth/schemas'
import { TextField } from '../auth/TextField'
import { Icon } from '../components/Icon'
import { api, ApiError, postJson } from '../lib/api'

// FR-AUTH-04, D-206: tài khoản giáo vụ cấp (mật khẩu tạm hoặc link mời) phải đặt mật khẩu riêng và xác nhận ngày sinh.
interface Prefill {
  username: string
  email: string | null
  displayName: string
  dateOfBirth: string | null
}

const schema = z
  .object({ newPassword: passwordSchema, confirm: z.string().min(1, 'Vui lòng nhập lại mật khẩu'), ...consentFields })
  .superRefine((v, ctx) => {
    if (v.newPassword !== v.confirm) ctx.addIssue({ code: 'custom', path: ['confirm'], message: 'Mật khẩu nhập lại không khớp' })
    checkConsent(v, ctx)
  })
type Values = z.infer<typeof schema>

const linkBtn = `${primaryBtn} px-6 text-center`

export function SetupAccountPage() {
  const token = useSearchParams()[0].get('token') ?? ''
  return token ? <InviteSetup token={token} /> : <SignedInSetup />
}

// Mở từ link mời trong email: token chỉ gửi trong body để không lọt vào log truy cập.
function InviteSetup({ token }: { token: string }) {
  const navigate = useNavigate()
  const info = useQuery({
    queryKey: ['setup-invite', token],
    queryFn: () => postJson<Prefill>('/auth/setup/invite/info', { token }),
    retry: false,
    staleTime: Infinity,
    refetchOnWindowFocus: false,
  })
  if (info.isPending) return <FullScreenLoading />
  if (info.isError) return <SetupProblem error={info.error} onRetry={() => info.refetch()} />
  return <SetupForm prefill={info.data} path="/auth/setup/invite" extra={{ token }} onDone={() => navigate('/', { replace: true })} />
}

// Đăng nhập bằng mật khẩu tạm: guard chuyển về đây; xong thì setupRequired tắt và trang tự về trang chủ.
function SignedInSetup() {
  const { user, loading } = useAuth()
  const pending = !!user?.setupRequired
  const info = useQuery({
    queryKey: ['setup-info', user?.id],
    queryFn: () => api<Prefill>('/auth/setup'),
    enabled: pending,
    retry: false,
  })
  if (loading) return <FullScreenLoading />
  if (!user) return <Navigate to={`/dang-nhap?next=${encodeURIComponent(SETUP_PATH)}`} replace />
  if (!pending) return <Navigate to="/" replace />
  if (info.isPending) return <FullScreenLoading />
  if (info.isError) return <SetupProblem error={info.error} onRetry={() => info.refetch()} />
  return <SetupForm prefill={info.data} path="/auth/setup" />
}

function SetupProblem({ error, onRetry }: { error: unknown; onRetry: () => void }) {
  const invalidLink = error instanceof ApiError && error.code === 'invalid_token'
  return (
    <AuthShell>
      <div className={cardClass}>
        {invalidLink ? (
          <>
            <AuthHeading title="Link thiết lập không còn dùng được">
              Link đã hết hạn hoặc đã được dùng. Hãy liên hệ giáo vụ của trung tâm để được gửi link mới.
            </AuthHeading>
            <Link to="/dang-nhap" className={linkBtn}>
              Về trang đăng nhập
            </Link>
          </>
        ) : (
          <>
            <AuthHeading title="Chưa tải được thông tin tài khoản">
              {error instanceof ApiError ? error.message : NETWORK_ERROR}
            </AuthHeading>
            <button type="button" onClick={onRetry} className={linkBtn}>
              Thử lại
            </button>
          </>
        )}
      </div>
    </AuthShell>
  )
}

interface FormProps {
  prefill: Prefill
  path: string
  extra?: Record<string, string>
  onDone?: () => void
}

function SetupForm({ prefill, path, extra, onDone }: FormProps) {
  const { completeSetup } = useAuth()
  const [serverError, setServerError] = useState('')
  const form = useForm<Values>({
    resolver: zodResolver(schema),
    mode: 'onTouched',
    defaultValues: { newPassword: '', confirm: '', dateOfBirth: prefill.dateOfBirth ?? '', termsAccepted: false, guardianConsent: false },
  })
  const {
    register,
    handleSubmit,
    setError,
    watch,
    formState: { errors, isSubmitting },
  } = form

  const onSubmit = async (v: Values) => {
    setServerError('')
    try {
      await completeSetup(path, { ...extra, newPassword: v.newPassword, ...consentPayload(v) })
      onDone?.()
    } catch (e) {
      setServerError(consentApiError(e, setError, v.dateOfBirth, ['newPassword']))
    }
  }

  return (
    <AuthShell>
      <FormProvider {...form}>
        <form onSubmit={handleSubmit(onSubmit)} noValidate className={cardClass}>
          <AuthHeading title={`Chào ${prefill.displayName}!`}>
            Trung tâm đã tạo sẵn tài khoản và khóa học cho bạn. Đặt mật khẩu riêng và xác nhận ngày sinh để bắt đầu học.
          </AuthHeading>
          <p className="rounded-sm bg-brand-soft px-4 py-3 text-sm font-bold text-brand-ink">
            Tên đăng nhập: <span className="break-all">{prefill.username}</span>
            {prefill.email && (
              <>
                {' · '}Email: <span className="break-all">{prefill.email}</span>
              </>
            )}
          </p>
          <div className="flex flex-col gap-2">
            <TextField
              id="newPassword"
              label="Mật khẩu mới"
              icon={lock}
              secret
              autoComplete="new-password"
              placeholder="Tối thiểu 8 ký tự"
              error={errors.newPassword?.message}
              {...register('newPassword')}
            />
            <PasswordStrength value={watch('newPassword')} />
          </div>
          <TextField
            id="confirm"
            label="Nhập lại mật khẩu"
            icon={lock}
            secret
            autoComplete="new-password"
            placeholder="Nhập lại mật khẩu"
            error={errors.confirm?.message}
            {...register('confirm')}
          />
          <ConsentFields />
          <ServerError text={serverError} />
          <button type="submit" disabled={isSubmitting} className={primaryBtn}>
            {isSubmitting ? 'Đang lưu...' : 'Lưu và vào học'}
            {!isSubmitting && <Icon src={arrow} />}
          </button>
        </form>
      </FormProvider>
    </AuthShell>
  )
}
