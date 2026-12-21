import { useState } from 'react'
import { WriteError } from '../admin/ui'
import { Card, DataTable } from '../../components/staff'
import { Confirm } from '../teaching/ui'
import { useAddAssistant, useRevokeStaff, useSetTeacher, type StaffBody, type StaffRow } from './api'
import { StaffForm } from './StaffForm'
import { Empty, fmtDate } from './ui'

interface Props {
  classId: number
  open: boolean
  staff: StaffRow[] // người đang phụ trách; làm mới theo trang chi tiết sau mỗi lệnh ghi
}

// FR-CLS-02, Figma gv-staff, gv-staff-change: đổi giáo viên chính, thêm và thu hồi trợ giảng (nội dung hộp thoại Phân công).
export function StaffPanel({ classId, open, staff }: Props) {
  const setTeacher = useSetTeacher(classId)
  const addAssistant = useAddAssistant(classId)
  const revoke = useRevokeStaff(classId)
  const [ask, setAsk] = useState<{ body: StaffBody; name: string } | null>(null)
  const [drop, setDrop] = useState<StaffRow | null>(null)
  const teacher = staff.find((s) => s.role === 'TEACHER')
  return (
    <div className="flex flex-col gap-4">
      <Card title="Đang phụ trách" flush>
        <DataTable
          bare
          caption="Đang phụ trách"
          rows={staff}
          rowKey={(s) => s.id}
          empty={<div className="px-4"><Empty text="Lớp chưa có người phụ trách." /></div>}
          rowMenuLabel={(s) => `Thao tác ${s.displayName}`}
          // Chỉ trợ giảng thu hồi được; giáo viên chính đổi qua form bên dưới.
          rowMenu={(s) => (open && s.role === 'ASSISTANT' ? [{ label: 'Thu hồi', danger: true, onSelect: () => setDrop(s) }] : null)}
          columns={[
            { key: 'name', header: 'Người dạy', render: (s) => s.displayName },
            { key: 'role', header: 'Vai trò', render: (s) => (s.role === 'TEACHER' ? 'Giáo viên chính' : 'Trợ giảng') },
            { key: 'range', header: 'Thời gian', render: (s) => `Từ ${fmtDate(s.assignedFrom)}${s.assignedTo ? ` đến ${fmtDate(s.assignedTo)}` : ''}` },
          ]}
        />
      </Card>
      {open ? (
        <div className="grid gap-4">
          <StaffForm role="TEACHER" submitLabel="Lưu phân công" error={setTeacher.error} onSubmit={(body, n) => setAsk({ body, name: n })} />
          <StaffForm role="ASSISTANT" submitLabel="Thêm trợ giảng" error={addAssistant.error} onSubmit={(body) => addAssistant.mutate(body)} />
        </div>
      ) : (
        <Empty text="Lớp đã đóng, không sửa được phân công." />
      )}
      {ask && (
        <Confirm
          title="Xác nhận đổi người phụ trách"
          body={`Trước: ${teacher?.displayName ?? 'Chưa có'} → Sau: ${ask.name}. Quyền truy cập đổi ngay: người cũ mất quyền với lớp khi phân công cũ kết thúc.`}
          busy={setTeacher.isPending}
          yes="Xác nhận thay đổi"
          onNo={() => setAsk(null)}
          onYes={() => setTeacher.mutate(ask.body, { onSettled: () => setAsk(null) })}
        />
      )}
      {drop && (
        <Confirm
          title="Thu hồi trợ giảng?"
          body={`${drop.displayName} sẽ mất quyền với lớp ngay.`}
          busy={revoke.isPending}
          error={revoke.isError ? <WriteError error={revoke.error} /> : undefined}
          yes="Thu hồi"
          onNo={() => {
            revoke.reset()
            setDrop(null)
          }}
          onYes={() => revoke.mutate(drop.id, { onSuccess: () => setDrop(null) })}
        />
      )}
    </div>
  )
}
