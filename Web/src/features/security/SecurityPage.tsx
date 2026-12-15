import { useState } from 'react'
import { useAuth } from '../../auth/AuthContext'
import { NETWORK_ERROR, rateLimitMessage } from '../../auth/formErrors'
import { MobileHeader } from '../../components/MobileHeader'
import { ApiError } from '../../lib/api'
import { Skeleton } from '../home/BlockState'
import { Modal } from '../practice/Modal'
import { pillNeutral } from '../practice/questions/ui'
import { describeDevice, useRevokeAll, useRevokeSession, useSessions, type DeviceSession } from './api'
import { btn, card, ChangePasswordForm } from './ChangePasswordForm'
import { DeleteAccountCard } from './DeleteAccountCard'

export { card }
const msgOf = (e: unknown) => (e instanceof ApiError ? (rateLimitMessage(e) ?? e.message) : NETWORK_ERROR)
const when = (iso: string) =>
  new Intl.DateTimeFormat('vi-VN', { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(iso))

function SessionRow({ s }: { s: DeviceSession }) {
  const revoke = useRevokeSession()
  return (
    <li className="flex flex-col gap-2 border-b border-line-subtle py-3 last:border-0 sm:flex-row sm:items-center">
      <div className="min-w-0 flex-1">
        <p className="flex flex-wrap items-center gap-2 text-base font-extrabold text-ink">
          {describeDevice(s.deviceLabel)}
          {s.current && <span className="rounded-full bg-brand-soft px-2.5 py-0.5 text-xs font-extrabold text-brand-ink">Thiết bị này</span>}
        </p>
        <p className="text-sm font-semibold text-ink-secondary">Đăng nhập lúc {when(s.createdAt)}</p>
        {revoke.isError && <p role="alert" className="text-sm font-bold text-danger">{msgOf(revoke.error)}</p>}
      </div>
      {!s.current && (
        <button type="button" disabled={revoke.isPending} onClick={() => revoke.mutate(s.id)}
          aria-label={`Đăng xuất ${describeDevice(s.deviceLabel)}, đăng nhập lúc ${when(s.createdAt)}`}
          className={`${btn} border border-line bg-surface text-danger`}>
          {revoke.isPending ? 'Đang đăng xuất…' : 'Đăng xuất'}
        </button>
      )}
    </li>
  )
}

export function SessionsCard() {
  const { logout } = useAuth()
  const sessions = useSessions()
  const revokeAll = useRevokeAll()
  const [confirming, setConfirming] = useState(false)

  const onConfirm = () =>
    revokeAll.mutate(undefined, {
      onSuccess: () => {
        setConfirming(false)
        void logout() // server đã thu hồi mọi phiên; dọn phiên phía client và về trang đăng nhập
      },
    })

  return (
    <section aria-labelledby="sessions-title" className={card}>
      <div>
        <h2 id="sessions-title" className="text-xl font-black text-ink">Thiết bị đang đăng nhập</h2>
        <p className="text-sm font-semibold text-ink-secondary">Thấy thiết bị lạ thì đăng xuất nó và đổi mật khẩu.</p>
      </div>
      {sessions.isPending ? (
        <Skeleton className="h-24 w-full" />
      ) : sessions.isError ? (
        <p role="alert" className="text-sm font-bold text-ink-secondary">
          Không tải được danh sách thiết bị.{' '}
          <button type="button" onClick={() => sessions.refetch()} className="min-h-11 font-extrabold text-brand-strong underline">Thử lại</button>
        </p>
      ) : (
        <ul>{sessions.data.map((s) => <SessionRow key={s.id} s={s} />)}</ul>
      )}
      <button type="button" onClick={() => setConfirming(true)} className={`${btn} border border-line bg-surface text-danger lg:self-start`}>
        Đăng xuất tất cả thiết bị
      </button>
      {confirming && (
        <Modal title="Đăng xuất tất cả thiết bị?" locked={revokeAll.isPending} onClose={() => setConfirming(false)}>
          <p className="mt-3 font-semibold text-ink-secondary">Mọi thiết bị, kể cả thiết bị này, sẽ phải đăng nhập lại.</p>
          {revokeAll.isError && <p role="alert" className="mt-3 text-sm font-bold text-danger">{msgOf(revokeAll.error)}</p>}
          <div className="mt-5 flex justify-end gap-3">
            <button type="button" data-autofocus disabled={revokeAll.isPending} onClick={() => setConfirming(false)} className={pillNeutral}>Hủy</button>
            <button type="button" disabled={revokeAll.isPending} onClick={onConfirm} className={`${btn} bg-danger text-white`}>
              {revokeAll.isPending ? 'Đang đăng xuất…' : 'Đăng xuất tất cả'}
            </button>
          </div>
        </Modal>
      )}
    </section>
  )
}

// HV-ACC-02, SEC-09: bảo mật tài khoản của học viên (đổi mật khẩu, thiết bị đăng nhập, tự xóa tài khoản).
export function SecurityPage() {
  return (
    <div className="flex flex-col gap-4 pb-8 lg:gap-6">
      <div className="md:hidden">
        <MobileHeader variant="detail" backTo="/ho-so" title="Bảo mật tài khoản" />
      </div>
      <header className="hidden flex-col gap-1 md:flex">
        <h1 className="text-4xl font-black leading-[49px] text-ink">Bảo mật tài khoản</h1>
        <p className="text-[15px] font-semibold text-ink-secondary">Đổi mật khẩu, quản lý thiết bị đang đăng nhập hoặc xóa tài khoản.</p>
      </header>
      <h1 className="sr-only md:hidden">Bảo mật tài khoản</h1>
      <div className="flex flex-col gap-4 lg:flex-row lg:items-start lg:gap-6">
        <section aria-labelledby="password-title" className={`${card} lg:flex-1`}>
          <h2 id="password-title" className="text-xl font-black text-ink">Đổi mật khẩu</h2>
          <ChangePasswordForm />
        </section>
        <div className="lg:flex-1"><SessionsCard /></div>
      </div>
      <DeleteAccountCard />
    </div>
  )
}
