import { Button, KeyValue } from '../../components/staff'
import { AdminDialog } from './AdminDialog'
import type { Role } from './api'
import { PermissionList } from './PermissionList'

// FR-ADM-04: xem nhanh vai trò, không sửa được ở đây; chỉ liệt kê quyền đang bật.
export function RoleInfoDialog({ role, onClose }: { role: Role; onClose: () => void }) {
  return (
    <AdminDialog title={role.name} subtitle="Thông tin vai trò" onClose={onClose} wide>
      <KeyValue
        items={[
          { label: 'Mã vai trò', value: role.code },
          { label: 'Loại', value: role.builtIn ? 'Mặc định' : 'Tự tạo' },
          { label: 'Số người', value: role.memberCount },
        ]}
      />
      <section className="flex flex-col gap-2">
        <h3 className="text-[15px] font-bold text-ink">Được làm gì ({role.permissions.length} quyền)</h3>
        <PermissionList codes={role.permissions} empty="Vai trò này chưa có quyền nào." />
      </section>
      <div className="flex justify-end">
        <Button onClick={onClose}>Đóng</Button>
      </div>
    </AdminDialog>
  )
}
