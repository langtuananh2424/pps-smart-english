import { Link } from 'react-router'
import { StateCard, stateBtnPrimary, stateBtnSecondary } from '../../components/states'
import { usePush } from '../../lib/push'

// Backend chưa có API bật/tắt theo loại: hiển thị, khóa, ghi "Cần chốt" (không tự thêm API).
const KINDS = ['Nhắc học, chuỗi ngày và bài đến hạn', 'Kết quả chấm và nhận xét', 'Xếp lớp và thay đổi lịch', 'Đơn hàng và hỗ trợ']

export function NotificationSettingsPage() {
  const { state, error, enable, disable } = usePush()
  if (state === 'denied')
    return (
      <StateCard
        tone="warn"
        badge="Trình duyệt đang chặn thông báo"
        title="Cài đặt thông báo"
        hint="Mở cài đặt của trang trong trình duyệt, cho phép Thông báo rồi thử lại."
        actions={
          <>
            <button type="button" onClick={() => window.location.reload()} className={stateBtnPrimary}>Thử lại</button>
            <Link to="/ho-so" className={stateBtnSecondary}>Về Hồ sơ</Link>
          </>
        }
      />
    )
  const on = state === 'on'
  const opt = (active: boolean) =>
    `flex min-h-12 flex-1 items-center gap-2 rounded-md border-[1.5px] px-4 font-extrabold disabled:opacity-60 ${active ? 'border-brand bg-subtle text-brand-ink' : 'border-line bg-surface text-ink'}`
  return (
    <section className="mx-auto max-w-3xl">
      <h1 className="text-[28px] font-black leading-9 text-ink">Cài đặt thông báo</h1>
      <p className="mt-1 font-semibold text-ink-secondary">Chọn những cập nhật bạn muốn nhận.</p>
      <div className="mt-5 rounded-lg border border-line-brand bg-surface p-4 shadow-edge-card">
        <h2 className="font-black text-ink">Thông báo trình duyệt</h2>
        {state === 'unsupported' ? (
          <p className="mt-2 text-sm font-semibold text-ink-secondary">Trình duyệt này chưa hỗ trợ thông báo đẩy. Bạn vẫn xem được thông báo trong ứng dụng.</p>
        ) : (
          <div role="group" aria-label="Web Push" className="mt-3 flex flex-col gap-3 sm:flex-row">
            <button type="button" aria-pressed={on} disabled={on} onClick={enable} className={opt(on)}>{on && '✓ '}Bật Web Push</button>
            <button type="button" aria-pressed={!on} disabled={!on} onClick={disable} className={opt(!on)}>{!on && '✓ '}Tắt Web Push</button>
          </div>
        )}
        {error && <p role="alert" className="mt-3 text-sm font-bold text-danger">{error}</p>}
      </div>
      <fieldset disabled className="mt-4 flex flex-col gap-2">
        <legend className="mb-1 text-sm font-bold text-ink-secondary">Loại thông báo muốn nhận (đang chờ chốt, chưa lưu được)</legend>
        {KINDS.map((k) => (
          <label key={k} className="flex min-h-12 items-center gap-3 rounded-md bg-input px-4 font-semibold text-ink opacity-70">
            <input type="checkbox" defaultChecked className="size-5 accent-brand" />
            {k}
          </label>
        ))}
      </fieldset>
    </section>
  )
}
