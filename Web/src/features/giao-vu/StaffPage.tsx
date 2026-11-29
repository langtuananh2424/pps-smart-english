import { useState } from 'react'
import { PageHead, Section, WriteError } from '../admin/ui'
import { btnOutline, Confirm, Gate, Pill, useNum } from '../teaching/ui'
import { useAddAssistant, useDetail, useRevokeStaff, useSetTeacher, type StaffBody, type StaffRow } from './api'
import { StaffForm } from './StaffForm'
import { BackLink, classPath, Empty, fmtDate, Row, Rows } from './ui'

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
      <BackLink to={classPath(classId)}>Về chi tiết lớp</BackLink>
      <PageHead kicker="Giáo vụ" title="Phân công giáo viên và trợ giảng" sub={`${name} · mỗi lớp có một giáo viên chính và ít nhất một trợ giảng đang phụ trách.`} />
      <Section title="Đang phụ trách">
        {staff.length === 0 && <Empty text="Lớp chưa có người phụ trách." />}
        <Rows>
          {staff.map((s) => (
            <Row key={s.id}>
              <span className="flex-1 font-black">
                {s.displayName} <Pill>{s.role === 'TEACHER' ? 'Giáo viên chính' : 'Trợ giảng'}</Pill>
              </span>
              <span className="flex-1 font-semibold text-ink-secondary">
                Từ {fmtDate(s.assignedFrom)}
                {s.assignedTo ? ` đến ${fmtDate(s.assignedTo)}` : ''}
              </span>
              {open && s.role === 'ASSISTANT' && (
                <button type="button" className={btnOutline} onClick={() => setDrop(s)} aria-label={`Thu hồi ${s.displayName}`}>
                  Thu hồi
                </button>
              )}
            </Row>
          ))}
        </Rows>
      </Section>
      {open ? (
        <>
          <StaffForm role="TEACHER" submitLabel="Lưu phân công" error={setTeacher.error} onSubmit={(body, n) => setAsk({ body, name: n })} />
          <StaffForm role="ASSISTANT" submitLabel="Thêm trợ giảng" error={addAssistant.error} onSubmit={(body) => addAssistant.mutate(body)} />
        </>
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
