import { PageHeader } from '../../components/staff'
import { ChangePasswordForm } from './ChangePasswordForm'
import { card, SessionsCard } from './SecurityPage'

// FR-AUTH-02: nhân sự (quản trị, giáo vụ, giáo viên) cũng tự đổi mật khẩu và quản lý thiết bị; tài khoản không có giao diện học viên không vào được /ho-so/bao-mat.
export function StaffSecurityPage() {
  return (
    <div className="flex flex-col gap-4 lg:gap-6">
      <PageHeader title="Bảo mật tài khoản" subtitle="Đổi mật khẩu và quản lý thiết bị đang đăng nhập." />
      <div className="flex flex-col gap-4 lg:flex-row lg:items-start lg:gap-6">
        <section aria-labelledby="password-title" className={`${card} lg:flex-1`}>
          <h2 id="password-title" className="text-xl font-black text-ink">Đổi mật khẩu</h2>
          <ChangePasswordForm />
        </section>
        <div className="lg:flex-1"><SessionsCard /></div>
      </div>
    </div>
  )
}
