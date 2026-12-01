import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { useLocation, useNavigate, useParams } from 'react-router'
import { ApiError } from '../../lib/api'
import { useAccountLock, type Account } from './accountsApi'
import { btnOutline, btnPrimary, FieldText, PageHead, reasonSchema, Section, WriteError } from './ui'

const BACK = '/quan-tri/tai-khoan'
const dangerBtn = 'inline-flex h-12 items-center justify-center rounded-sm bg-danger-fg px-4 text-[15px] font-extrabold text-white disabled:opacity-60'

// Thông điệp riêng cho hai lỗi nghiệp vụ của D-184, còn lại dùng WriteError.
function LockError({ error }: { error: unknown }) {
  if (error instanceof ApiError && error.status === 409) {
    const text = error.code === 'last_admin' ? 'Không thể khóa quản trị viên cuối cùng còn hoạt động.' : error.code === 'self_lock' ? 'Bạn không thể tự khóa tài khoản của mình.' : null
    if (text) return <p role="alert" className="font-bold text-danger-fg">{text}</p>
  }
  return <WriteError error={error} />
}

// FR-ADM-07 (Figma 755:19337 / 755:19367): xác nhận khóa (bắt buộc lý do) hoặc mở khóa (không lý do).
export function AccountConfirmPage({ mode }: { mode: 'lock' | 'unlock' }) {
  const id = Number(useParams().id)
  const account = (useLocation().state as { account?: Account } | null)?.account
  const navigate = useNavigate()
  const write = useAccountLock(mode)
  const form = useForm<{ reason: string }>({ resolver: zodResolver(reasonSchema), defaultValues: { reason: '' } })
  const lock = mode === 'lock'
  const run = async (reason?: string) => {
    await write.mutateAsync({ id, reason }).then(() => navigate(BACK), () => {})
  }
  const submit = form.handleSubmit(({ reason }) => run(reason))
  const who = account ? `${account.displayName || account.email} (${account.email})` : `Tài khoản #${id}`
  return (
    <form onSubmit={lock ? submit : (e) => { e.preventDefault(); void run() }} className="flex flex-col gap-4">
      <PageHead
        title={lock ? 'Khóa tài khoản' : 'Mở khóa tài khoản'}
        sub={lock ? 'Người dùng bị khóa không đăng nhập được cho đến khi được mở khóa.' : 'Người dùng sẽ đăng nhập lại được sau khi mở khóa.'}
      />
      <Section title="Thông tin xác nhận">
        <p className="font-semibold text-ink-secondary">{who}</p>
        {lock && <FieldText id="reason" label="Lý do · Bắt buộc" reg={form.register('reason')} error={form.formState.errors.reason} placeholder="Nhập lý do thao tác" />}
      </Section>
      <section className="rounded-lg border border-line-brand bg-reward-bg p-4">
        <h2 className="text-lg font-black text-reward-fg">Sẽ ghi nhật ký</h2>
        <p className="font-semibold text-ink-secondary">Nhật ký lưu người thực hiện{lock ? ' và lý do' : ''}.</p>
      </section>
      {write.isError && <LockError error={write.error} />}
      <div className="flex flex-col gap-3 md:flex-row">
        <button type="submit" disabled={write.isPending} className={lock ? dangerBtn : btnPrimary}>
          {lock ? 'Khóa tài khoản' : 'Mở khóa'}
        </button>
        <button type="button" onClick={() => navigate(BACK)} className={btnOutline}>
          Hủy
        </button>
      </div>
    </form>
  )
}
