import { AdminDialog } from '../admin/AdminDialog'
import { Button } from '../../components/staff'
import type { Detail } from './api'
import { ClassForm } from './ClassForm'
import { FormDialog } from './FormDialog'
import { HistoryPanel } from './HistoryPanel'
import { StaffPanel } from './StaffPanel'
import { TutoringForm } from './TutoringForm'
import type { DialogName } from './useDialogParam'

interface Props {
  name: DialogName
  userId: number // học viên của hộp thoại Lịch sử
  d: Detail
  onClose: () => void
  onNotice: (text: string) => void
}

// Hộp thoại thao tác của trang chi tiết lớp (#194): sửa lớp, phân công, kèm 1-1, lịch sử học viên.
export function ClassDialogs({ name, userId, d, onClose, onNotice }: Props) {
  const { info } = d
  // Lớp đã đóng: sửa và kèm 1-1 không mở (như không có param); phân công vẫn xem được.
  if ((name === 'sua' || name === 'kem') && info.status !== 'OPEN') return null
  if (name === 'sua')
    return (
      <FormDialog title="Sửa lớp" subtitle={info.name} onClose={onClose}>
        {({ onState, cancel }) => <ClassForm initial={info} onSaved={onClose} onCancel={cancel} onState={onState} />}
      </FormDialog>
    )
  if (name === 'kem')
    return (
      <FormDialog title="Tạo buổi kèm 1-1" subtitle={`${info.name} · học viên và trợ giảng thuộc cùng lớp`} onClose={onClose}>
        {({ onState, cancel }) => (
          <TutoringForm
            classId={info.id}
            d={d}
            onState={onState}
            onCancel={cancel}
            onSaved={() => {
              onNotice('Đã tạo buổi kèm 1-1.')
              onClose()
            }}
          />
        )}
      </FormDialog>
    )
  if (name === 'phan-cong')
    return (
      <AdminDialog title="Phân công" subtitle={`${info.name} · một giáo viên chính và ít nhất một trợ giảng`} wide onClose={onClose}>
        <StaffPanel classId={info.id} open={info.status === 'OPEN'} staff={d.staff.filter((s) => s.active)} />
        <div className="flex justify-end">
          <Button onClick={onClose}>Đóng</Button>
        </div>
      </AdminDialog>
    )
  if (!userId) return null
  const who = d.members?.find((m) => m.userId === userId)?.displayName
  return (
    <AdminDialog title="Lịch sử xếp lớp" subtitle={who ? `${who} · thay đổi theo thời gian` : 'Thay đổi theo thời gian của học viên'} wide onClose={onClose}>
      <HistoryPanel userId={userId} />
    </AdminDialog>
  )
}
