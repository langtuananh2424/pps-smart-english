import { Link } from 'react-router'
import { useAuth } from '../../auth/AuthContext'
import { StateCard, stateBtnPrimary, stateBtnSecondary } from '../../components/states'
import { usePush } from '../../lib/push'
import { useNotificationSettings } from './api'

export function NotificationSettingsPage() {
  const { user } = useAuth()
  const { settings, save } = useNotificationSettings(user?.id)
  const { state, error, enable, disable } = usePush()
  const on = state === 'on'
  const opt = (active: boolean) =>
    `flex min-h-12 flex-1 items-center gap-2 rounded-md border-[1.5px] px-4 font-extrabold disabled:opacity-60 ${active ? 'border-brand bg-subtle text-brand-ink' : 'border-line bg-surface text-ink'}`
  return (
    <section className="mx-auto max-w-3xl">
      <h1 className="text-[28px] font-black leading-9 text-ink">Cài đặt thông báo</h1>
      {state === 'denied' ? (
        <div className="mt-5">
          <StateCard
            tone="warn"
            title="Trình duyệt đang chặn thông báo"
            hint="Mở cài đặt của trang trong trình duyệt, cho phép Thông báo rồi thử lại."
            actions={
              <>
                <button type="button" onClick={() => window.location.reload()} className={stateBtnPrimary}>Thử lại</button>
                <Link to="/ho-so" className={stateBtnSecondary}>Về Hồ sơ</Link>
              </>
            }
          />
        </div>
      ) : (
        <div className="mt-5 rounded-lg border border-line-brand bg-surface p-4 shadow-edge-card">
          <h2 className="font-black text-ink">Thông báo trình duyệt</h2>
          {state === 'unsupported' ? (
            <p className="mt-2 text-sm font-semibold text-ink-secondary">Trình duyệt này chưa hỗ trợ thông báo đẩy.</p>
          ) : (
            <div role="group" aria-label="Web Push" className="mt-3 flex flex-col gap-3 sm:flex-row">
              <button type="button" aria-pressed={on} disabled={on} onClick={enable} className={opt(on)}>{on && '✓ '}Bật Web Push</button>
              <button type="button" aria-pressed={!on} disabled={!on} onClick={disable} className={opt(!on)}>{!on && '✓ '}Tắt Web Push</button>
            </div>
          )}
          {error && <p role="alert" className="mt-3 text-sm font-bold text-danger">{error}</p>}
        </div>
      )}
      <fieldset disabled={save.isPending} aria-busy={settings.isPending || save.isPending} className="mt-4 flex flex-col gap-2">
        <legend className="mb-1 text-sm font-bold text-ink-secondary">Nhóm thông báo đẩy</legend>
        <p className="text-sm font-semibold text-ink-secondary">Tắt nhóm chỉ tắt thông báo đẩy. Bạn vẫn xem được tin trong mục Thông báo.</p>
        {settings.isPending && <p role="status" className="text-sm text-ink-secondary">Đang tải cài đặt…</p>}
        {settings.data?.map(({ group, label, enabled }) => (
          <label key={group} className="flex min-h-12 items-center gap-3 rounded-md bg-input px-4 font-semibold text-ink">
            <input
              type="checkbox"
              checked={enabled}
              className="size-5 shrink-0 accent-brand"
              onChange={(event) => save.mutate({ group, enabled: event.currentTarget.checked })}
            />
            {label}
          </label>
        ))}
      </fieldset>
      {settings.isError && (
        <div className="mt-3 flex items-center gap-3">
          <p role="alert" className="text-sm font-bold text-danger">Không tải được cài đặt.</p>
          <button type="button" onClick={() => void settings.refetch()} className={stateBtnSecondary}>Tải lại</button>
        </div>
      )}
      {save.isError && <p role="alert" className="mt-3 text-sm font-bold text-danger">Không lưu được cài đặt. Hãy thử lại.</p>}
    </section>
  )
}
