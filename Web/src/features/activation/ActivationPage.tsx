import { useQuery } from '@tanstack/react-query'
import { Link, useParams } from 'react-router'
import { useAuth } from '../../auth/AuthContext'
import { LoadError, LoadingState, StateCard, stateBtnPrimary, stateBtnSecondary } from '../../components/states'
import { api, ApiError } from '../../lib/api'
import { useLinkPreview, useRedeem, type LinkPreview } from './api'

// Backend chỉ trả 404 chung cho mã sai/hết hạn/thu hồi nên ba trạng thái này chung một thông báo [cần chốt nếu muốn tách].
const FAILS: Record<string, { badge: string; title: string; hint: string }> = {
  activation_link_already_used: { badge: 'Đã dùng link', title: 'Bạn đã dùng link này rồi', hint: 'Mỗi tài khoản chỉ nhận khóa từ mỗi link một lần.' },
  activation_link_exhausted: { badge: 'Hết lượt dùng', title: 'Link đã hết lượt dùng', hint: 'Hãy liên hệ người gửi link để nhận link mới.' },
  activation_link_invalid: { badge: 'Link không dùng được', title: 'Link không hợp lệ hoặc đã hết hạn', hint: 'Link có thể đã bị thu hồi hoặc quá hạn. Hãy liên hệ người gửi link.' },
}

const HomeLink = ({ secondary = false }: { secondary?: boolean }) => (
  <Link to="/" className={secondary ? stateBtnSecondary : stateBtnPrimary}>
    Về Trang chủ
  </Link>
)

const Failure = ({ code }: { code: string }) => {
  const f = FAILS[code] ?? FAILS.activation_link_invalid
  return <StateCard role="alert" tone="danger" cam="heDau" {...f} actions={<HomeLink />} />
}

const Row = ({ label, value }: { label: string; value: string }) => (
  <div className="flex flex-col gap-1 border-b border-line-subtle py-3 last:border-0 sm:flex-row sm:justify-between">
    <dt className="font-extrabold text-ink">{label}</dt>
    <dd className="font-semibold text-ink-secondary sm:w-1/2">{value}</dd>
  </div>
)

const days = (d: number | null) => (d ? `${d} ngày` : '—')
const quota = (q: number | null) => (q ? `${q} lượt chấm` : '—')

function Landing({ p, onRedeem, pending, error }: { p: LinkPreview; onRedeem: () => void; pending: boolean; error: string }) {
  return (
    <section className="mx-auto max-w-3xl">
      <h1 className="text-[28px] font-black leading-9 text-ink">Kích hoạt khóa học</h1>
      <p className="mt-1 font-semibold text-ink-secondary">Xem thông tin trước khi sử dụng link bạn nhận được.</p>
      <div className="mt-6 rounded-lg border border-line-brand bg-surface p-5 shadow-edge-card">
        <h2 className="text-lg font-black text-ink">Quyền lợi</h2>
        <dl className="mt-2">
          <Row label="Khóa học" value={p.productName} />
          <Row label="Thời hạn" value={days(p.accessDays)} />
          <Row label="Lượt chấm kèm theo" value={quota(p.aiQuota)} />
        </dl>
      </div>
      {error && <p role="alert" className="mt-4 text-sm font-bold text-danger">{error}</p>}
      <button type="button" onClick={onRedeem} disabled={pending} className={`${stateBtnPrimary} mt-5 disabled:opacity-60`}>
        {pending ? 'Đang kích hoạt...' : 'Kích hoạt'}
      </button>
    </section>
  )
}

const VerifyEmail = () => (
  <StateCard
    tone="warn"
    cam="chao"
    badge="Email chưa xác thực"
    title="Xác thực email để kích hoạt"
    hint="Hãy xác thực email trước khi nhận khóa. Kiểm tra hộp thư hoặc gửi lại email xác thực."
    actions={<HomeLink secondary />}
  />
)

// Trang đích của link kích hoạt: /activate/:token (URL do AdminActivationLinkService tạo).
export function ActivationPage() {
  const { token = '' } = useParams()
  const { user } = useAuth()
  const preview = useLinkPreview(token)
  const redeem = useRedeem(token)
  const me = useQuery({ queryKey: ['me'], queryFn: () => api<{ emailVerified?: boolean }>('/me'), enabled: !!user })

  if (redeem.isSuccess) {
    const until = redeem.data.expiresAt && new Date(redeem.data.expiresAt).toLocaleDateString('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh' })
    return (
      <StateCard
        tone="success"
        cam="mung"
        badge="Kích hoạt thành công"
        title="Khóa học đã được mở"
        hint={until ? `Khóa hết hạn ngày ${until}. Bạn có thể vào học ngay.` : 'Bạn có thể vào học ngay.'}
        actions={<Link to="/bai-giang" className={stateBtnPrimary}>Vào học</Link>}
      />
    )
  }
  if (preview.isPending) return <LoadingState />
  if (preview.isError) {
    const e = preview.error
    return e instanceof ApiError && e.status === 404 ? <Failure code="activation_link_invalid" /> : <LoadError error={e} onRetry={() => preview.refetch()} />
  }

  const p = preview.data
  const err = redeem.error
  if (!user) {
    const next = encodeURIComponent(`/activate/${encodeURIComponent(token)}`)
    return (
      <StateCard
        cam="doc"
        badge={p.productName}
        title="Đăng nhập để kích hoạt"
        hint="Hệ thống sẽ đưa bạn trở lại link sau khi đăng nhập. Bạn cần có tài khoản để nhận khóa từ link này."
        actions={<Link to={`/dang-nhap?next=${next}`} className={stateBtnPrimary}>Đăng nhập để kích hoạt</Link>}
      />
    )
  }
  if (me.data?.emailVerified === false || (err instanceof ApiError && err.code === 'email_not_verified')) return <VerifyEmail />
  if (err instanceof ApiError && FAILS[err.code]) return <Failure code={err.code} />
  const msg = err ? (err instanceof ApiError ? err.message : 'Không kết nối được máy chủ, vui lòng thử lại.') : ''
  return <Landing p={p} onRedeem={() => redeem.mutate()} pending={redeem.isPending} error={msg} />
}
