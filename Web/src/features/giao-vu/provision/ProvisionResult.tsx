import { useEffect, useState } from 'react'
import { useBlocker } from 'react-router'
import { Button, Card, DataTable, KeyValue } from '../../../components/staff'
import { Modal } from '../../practice/Modal'
import { credentialsCsv, saveBlob, type CheckResult } from './api'
import { rowActions } from './RowsTable'

interface Props {
  result: CheckResult
  courseTitle: string
  className: string | null
  onNext: () => void
}

// Kết quả sau khi ghi. Mật khẩu tạm chỉ có ở đây (máy chủ không lưu bản rõ): nhắc tải về trước khi rời trang.
export function ProvisionResult({ result, courseTitle, className, onNext }: Props) {
  const passwords = result.rows.filter((r) => r.tempPassword)
  const [saved, setSaved] = useState(passwords.length === 0)
  const [leaving, setLeaving] = useState(false)
  const blocker = useBlocker(!saved) // rời trang trong app (menu, Back) khi chưa tải mật khẩu tạm
  const asking = leaving || blocker.state === 'blocked'
  const s = result.summary

  useEffect(() => {
    if (saved) return
    const warn = (e: BeforeUnloadEvent) => e.preventDefault()
    window.addEventListener('beforeunload', warn)
    return () => window.removeEventListener('beforeunload', warn)
  }, [saved])

  const download = () => {
    saveBlob(new Blob([credentialsCsv(result.rows)], { type: 'text/csv;charset=utf-8' }), 'mat-khau-tam-hoc-vien.csv')
    setSaved(true)
  }
  const invites = result.rows.filter((r) => r.credential === 'INVITE').length
  const skipped = result.rows.filter((r) => r.status === 'ERROR')

  return (
    <div className="flex flex-col gap-4">
      <div role="status" className="rounded-[12px] bg-brand-soft p-4 text-brand-ink">
        <p className="text-base font-black">Đã cấp xong cho {s.created + s.reused} học viên</p>
        <p className="text-[13px] font-semibold">
          {courseTitle}
          {className ? ` · lớp ${className}` : ''}. Thao tác đã được ghi vào nhật ký.
        </p>
      </div>
      <Card title="Tóm tắt">
        <KeyValue
          items={[
            { label: 'Tài khoản mới', value: s.created },
            { label: 'Dùng tài khoản có sẵn', value: s.reused },
            { label: 'Xếp vào lớp', value: s.placed },
            { label: 'Email mời đã gửi', value: invites },
            { label: 'Mật khẩu tạm đã cấp', value: passwords.length },
            { label: 'Dòng bỏ qua', value: skipped.length },
          ]}
        />
      </Card>
      {passwords.length > 0 && (
        <Card
          title="Mật khẩu tạm"
          action={
            <Button variant="primary" onClick={download}>
              Tải danh sách (CSV)
            </Button>
          }
        >
          <p role="alert" className="mb-3 rounded-[8px] bg-reward-bg p-3 text-[13px] font-bold text-reward-fg">
            Mật khẩu tạm chỉ hiện một lần. Hãy tải danh sách về và phát riêng cho từng học viên; rời trang này là không xem lại được. Mật khẩu hết hạn sau 14 ngày nếu học viên chưa đổi.
          </p>
          <DataTable
            caption="Mật khẩu tạm của học viên"
            rows={passwords}
            rowKey={(r) => r.row}
            columns={[
              { key: 'name', header: 'Họ và tên', render: (r) => r.fullName },
              { key: 'username', header: 'Tên đăng nhập', render: (r) => <span className="break-all">{r.username}</span> },
              { key: 'pw', header: 'Mật khẩu tạm', render: (r) => <code className="font-mono text-[14px] font-bold tracking-wider">{r.tempPassword}</code> },
            ]}
          />
        </Card>
      )}
      {skipped.length > 0 && (
        <Card title="Dòng bị bỏ qua">
          <ul className="flex flex-col gap-1 text-[13px]">
            {skipped.map((r) => (
              <li key={r.row}>
                Dòng {r.row} ({r.username || r.email || 'chưa có tên đăng nhập'}): <span className="font-bold text-danger-fg">{r.error}</span>
              </li>
            ))}
          </ul>
        </Card>
      )}
      {result.rows.some((r) => r.status !== 'ERROR') && (
        <Card title="Chi tiết">
          <ul className="flex flex-col gap-1 text-[13px]">
            {result.rows
              .filter((r) => r.status !== 'ERROR')
              .map((r) => (
                <li key={r.row}>
                  <span className="font-bold">{r.fullName || r.username}</span>: {rowActions(r) || 'Không thay đổi'}
                </li>
              ))}
          </ul>
        </Card>
      )}
      <Button className="self-start" onClick={() => (saved ? onNext() : setLeaving(true))}>
        Nhập danh sách khác
      </Button>
      {asking && (
        <Modal
          title="Chưa tải mật khẩu tạm"
          onClose={() => {
            setLeaving(false)
            blocker.reset?.()
          }}
        >
          <p className="mt-2 text-[13px] text-ink-secondary">Nếu tiếp tục, bạn sẽ không xem lại được mật khẩu tạm của lô này và phải cấp lại cho học viên.</p>
          <div className="mt-5 flex flex-wrap justify-end gap-2">
            <Button
              variant="primary"
              data-autofocus
              onClick={() => {
                download()
                setLeaving(false)
                blocker.proceed?.()
              }}
            >
              Tải danh sách
            </Button>
            <Button variant="danger" onClick={() => (blocker.state === 'blocked' ? blocker.proceed() : onNext())}>
              Rời đi, không tải
            </Button>
          </div>
        </Modal>
      )}
    </div>
  )
}
