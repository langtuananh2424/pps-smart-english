import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { useLocation, useNavigate, useParams } from 'react-router'
import { Button, Card, PageHeader, listUrl } from '../../components/staff'
import { ApiError } from '../../lib/api'
import { useAccountLock, type Account } from './accountsApi'
import { TextField } from './staffFields'
import { reasonSchema, WriteError } from './ui'

const BACK = '/quan-tri/tai-khoan'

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
    await write.mutateAsync({ id, reason }).then(() => navigate(listUrl(BACK)), () => {})
  }
  const submit = form.handleSubmit(({ reason }) => run(reason))
  const who = account ? `${account.displayName || account.username} (${account.username})` : `Tài khoản #${id}`
  return (
    <form onSubmit={lock ? submit : (e) => { e.preventDefault(); void run() }} className="flex flex-col gap-4">
      <PageHeader
        breadcrumb={[{ label: 'Tài khoản', to: BACK }, { label: lock ? 'Khóa' : 'Mở khóa' }]}
        title={lock ? 'Khóa tài khoản' : 'Mở khóa tài khoản'}
        subtitle={lock ? 'Người dùng bị khóa không đăng nhập được cho đến khi được mở khóa.' : 'Người dùng sẽ đăng nhập lại được sau khi mở khóa.'}
        actions={
          <>
            <Button onClick={() => navigate(listUrl(BACK))}>Hủy</Button>
            <Button type="submit" variant={lock ? 'danger' : 'primary'} disabled={write.isPending}>
              {lock ? 'Khóa tài khoản' : 'Mở khóa'}
            </Button>
          </>
        }
      />
      {write.isError && <LockError error={write.error} />}
      <div className="grid gap-4 lg:grid-cols-2">
        <Card title="Thông tin xác nhận">
          <div className="flex flex-col gap-3">
            <p className="text-[13px] font-bold text-ink">{who}</p>
            {lock && <TextField id="reason" label="Lý do · Bắt buộc" reg={form.register('reason')} error={form.formState.errors.reason} placeholder="Nhập lý do thao tác" />}
          </div>
        </Card>
        <Card title="Sẽ ghi nhật ký">
          <p className="text-[13px] text-ink-secondary">Nhật ký lưu người thực hiện{lock ? ' và lý do' : ''}.</p>
        </Card>
      </div>
    </form>
  )
}
