import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { Button, Card } from '../../../components/staff'
import { WriteError } from '../../admin/ui'
import { Field, fmtDate } from '../ui'
import { useResetTempPassword } from './api'

const schema = z.object({ username: z.string().trim().min(1, 'Nhập tên đăng nhập của học viên') })
type Values = z.infer<typeof schema>

// D-208: học viên không có email không tự lấy lại mật khẩu được; giáo vụ cấp lại mật khẩu tạm theo tên đăng nhập.
export function ResetTempPasswordCard() {
  const reset = useResetTempPassword()
  const { register, handleSubmit, formState: { errors } } = useForm<Values>({ resolver: zodResolver(schema), defaultValues: { username: '' } })
  const done = reset.data

  return (
    <Card title="Cấp lại mật khẩu tạm">
      <form onSubmit={handleSubmit((v) => reset.mutate(v.username))} noValidate className="flex flex-col gap-3">
        <p className="text-[13px] text-ink-secondary">
          Dùng khi học viên quên mật khẩu mà tài khoản không có email. Mật khẩu cũ và mọi phiên đăng nhập của học viên hết hiệu lực; lần đăng
          nhập tới học viên phải tự đặt mật khẩu mới.
        </p>
        <div className="md:max-w-sm">
          <Field id="reset-username" label="Tên đăng nhập của học viên" placeholder="vd: an.nguyen" reg={register('username')} error={errors.username} />
        </div>
        {reset.isError && <WriteError error={reset.error} />}
        <Button type="submit" variant="secondary" className="self-start" disabled={reset.isPending}>
          {reset.isPending ? 'Đang cấp...' : 'Cấp mật khẩu tạm'}
        </Button>
        {done && (
          <div role="status" className="rounded-[8px] bg-reward-bg p-3 text-[13px] text-reward-fg">
            <p className="font-bold">
              Mật khẩu tạm của {done.displayName ? `${done.displayName} (${done.username})` : done.username}:{' '}
              <code className="font-mono text-[14px] tracking-wider">{done.tempPassword}</code>
            </p>
            <p>Chỉ hiện một lần, hết hạn ngày {fmtDate(done.expiresAt)}. Hãy phát riêng cho học viên.</p>
          </div>
        )}
      </form>
    </Card>
  )
}
