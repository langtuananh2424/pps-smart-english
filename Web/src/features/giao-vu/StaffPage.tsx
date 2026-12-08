import { useState } from 'react'
import { WriteError } from '../admin/ui'
import { Card, DataTable, PageHeader } from '../../components/staff'
import { Confirm, Gate, useNum } from '../teaching/ui'
import { useAddAssistant, useDetail, useRevokeStaff, useSetTeacher, type StaffBody, type StaffRow } from './api'
import { StaffForm } from './StaffForm'
import { classPath, Empty, fmtDate, GV } from './ui'

// FR-CLS-02, Figma gv-staff, gv-staff-change: đổi giáo viên chính, thêm và thu hồi trợ giảng.
export function StaffPage() {
  const id = useNum('id')
  const q = useDetail(id)
  return <Gate q={q}>{(d) => <Editor classId={id} name={d.info.name} open={d.info.status === 'OPEN'} staff={d.staff.filter((s) => s.active)} />}</Gate>
}

function Editor({ classId, name, open, staff }: { classId: number; name: string; open: boolean; staff: StaffRow[] }) {
  const setTeacher = useSetTeacher(classId)
  const addAssistant = useAddAssistant(classId)
  const revoke = useRevokeStaff(classId)
  const [ask, setAsk] = useState<{ body: StaffBody; name: string } | null>(null)
  const [drop, setDrop] = useState<StaffRow | null>(null)
  const teacher = staff.find((s) => s.role === 'TEACHER')
  return (
    <>
      <PageHeader
        breadcrumb={[{ label: 'Lớp học', to: `${GV}/lop` }, { label: name, to: classPath(classId) }, { label: 'Phân công' }]}
        title="Phân công"
        subtitle={`${name} · một giáo viên chính và ít nhất một trợ giảng`}
      />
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
        <div className="grid gap-4 lg:grid-cols-2">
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
    </>
  )
}
