import { LogoutGlyph, useCleanLogout, type SwapTarget } from '../../layout/ShellFrame'
import { StaffUserCard } from './StaffUserCard'

/** Chân sidebar và menu trượt: thẻ người dùng (menu Bảo mật, Học viên) và nút Đăng xuất. */
export function StaffAccountActions({
  swap,
  security,
  collapsed = false,
  inline = false,
  popLeft = false,
  onNavigate,
}: {
  swap: SwapTarget | null
  security: string
  collapsed?: boolean
  inline?: boolean
  popLeft?: boolean
  onNavigate?: () => void
}) {
  const doLogout = useCleanLogout()
  return (
    <>
      <StaffUserCard swap={swap} security={security} collapsed={collapsed} inline={inline} popLeft={popLeft} onNavigate={onNavigate} />
      <button
        type="button"
        title="Đăng xuất"
        aria-label="Đăng xuất"
        onClick={() => void doLogout()}
        className={`flex min-h-12 items-center justify-center gap-2 rounded-md border-[1.5px] border-line text-[15px] font-extrabold text-danger-fg transition-colors hover:bg-danger-bg/60 md:min-h-11 ${
          collapsed ? 'px-1' : 'w-full px-3'
        }`}
      >
        <LogoutGlyph size={20} />
        {!collapsed && <span>Đăng xuất</span>}
      </button>
    </>
  )
}
