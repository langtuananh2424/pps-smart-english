import { Button, ButtonLink } from '../../components/staff'
import { AdminDialog } from './AdminDialog'
import { rbacWrites, useRbacWrite, type Role } from './api'
import { ReasonConfirmDialog } from './ReasonConfirmDialog'

// D-222: chỉ xóa được vai trò tự tạo và không còn người mang; hai ca kia thì nói lý do (máy chủ cũng chặn).
export function RoleDeleteDialog({ role, onClose, onDeleted }: { role: Role; onClose: () => void; onDeleted: () => void }) {
  const write = useRbacWrite<void>()
  if (role.builtIn) {
    return (
      <AdminDialog title={`Không xóa được “${role.name}”`} onClose={onClose}>
        <p className="text-[14px] font-semibold text-ink">
          Đây là vai trò mặc định, hệ thống đang dùng trực tiếp nên không xóa được. Bạn vẫn đổi được tên và quyền. Chỉ xóa được vai trò “Tự tạo”.
        </p>
        <div className="flex justify-end">
          <Button onClick={onClose}>Đóng</Button>
        </div>
      </AdminDialog>
    )
  }
  if (role.memberCount > 0) {
    return (
      <AdminDialog title={`Chưa xóa được “${role.name}”`} onClose={onClose}>
        <p className="text-[14px] font-semibold text-ink">
          Còn {role.memberCount} người mang vai trò này. Mở danh sách những người này, bấm “Phân quyền” để gỡ vai trò rồi quay lại xóa.
        </p>
        <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <Button onClick={onClose}>Đóng</Button>
          <ButtonLink to={`/quan-tri/tai-khoan?role=${role.code}`} variant="primary">
            Mở danh sách
          </ButtonLink>
        </div>
      </AdminDialog>
    )
  }
  return (
    <ReasonConfirmDialog
      title={`Xóa vai trò “${role.name}”?`}
      consequence={`Vai trò ${role.code} và ${role.permissions.length} quyền đã chọn sẽ bị xóa, không khôi phục được. Không có ai đang mang vai trò này.`}
      confirmLabel="Xóa vai trò"
      danger
      busy={write.isPending}
      error={write.error}
      onConfirm={(reason) => write.mutate({ reason, call: (r) => rbacWrites.deleteRole(role.id, r).then(onDeleted) })}
      onClose={onClose}
    />
  )
}
