import { useState } from 'react'
import { WriteError } from '../admin/ui'
import { Button, ButtonLink, Card, KeyValue, PageHeader, Status } from '../../components/staff'
import { CLASS_STATUS, MODE_LABEL } from '../teaching/format'
import { Confirm, Gate, useNum } from '../teaching/ui'
import { useCloseClass, useDetail } from './api'
import { MembersSection } from './MembersSection'
import { ClassDialogs } from './ClassDialogs'
import { fmtDate, GV } from './ui'
import { useDialogParam } from './useDialogParam'

// FR-CLS-01..04: thông tin lớp, người dạy, học viên đang học; đóng lớp có xác nhận.
export function ClassDetailPage() {
  const id = useNum('id')
  const q = useDetail(id)
  const close = useCloseClass(id)
  const [asking, setAsking] = useState(false)
  const [notice, setNotice] = useState('')
  const dlg = useDialogParam()
  return (
    <Gate q={q}>
      {({ info, staff, members }) => (
        <>
          <PageHeader
            breadcrumb={[{ label: 'Lớp học', to: `${GV}/lop` }, { label: info.name }]}
            title={info.name}
            status={<Status tone={info.status === 'CLOSED' ? 'neutral' : 'success'}>{CLASS_STATUS[info.status] ?? info.status}</Status>}
            subtitle={`${info.courseTitle} · ${MODE_LABEL[info.mode]} · Sĩ số ${info.activeMembers}/${info.capacity}`}
            actions={
              <>
                <ButtonLink to={`${GV}/lich?classId=${id}`}>Lịch lớp</ButtonLink>
                {info.status === 'OPEN' && (
                  <>
                    <Button onClick={() => dlg.open('kem')}>Kèm 1-1</Button>
                    <Button onClick={() => dlg.open('sua')}>Sửa</Button>
                    <Button variant="danger" onClick={() => setAsking(true)}>
                      Đóng lớp
                    </Button>
                  </>
                )}
              </>
            }
          />
          {notice && (
            <p role="status" className="rounded-[8px] bg-subtle px-3 py-2 text-[13px] font-bold text-brand-strong">
              {notice}
            </p>
          )}
          <div className="flex flex-col gap-4 lg:flex-row lg:items-start">
            <div className="flex min-w-0 flex-1 flex-col gap-4">
              <Card title="Thông tin lớp">
                <KeyValue
                  items={[
                    { label: 'Khóa học', value: info.courseTitle },
                    { label: 'Hình thức', value: MODE_LABEL[info.mode] },
                    { label: 'Sĩ số', value: `${info.activeMembers}/${info.capacity}` },
                    { label: 'Bắt đầu', value: fmtDate(info.startsOn) },
                    { label: 'Kết thúc', value: fmtDate(info.endsOn) },
                  ]}
                />
              </Card>
              <MembersSection info={info} members={members ?? []} onHistory={(userId) => dlg.open('lich-su', userId)} />
            </div>
            <div className="flex flex-col gap-4 lg:w-[360px] lg:shrink-0">
              <Card
                title="Người dạy"
                action={
                  info.status === 'OPEN' && (
                    <Button variant="ghost" onClick={() => dlg.open('phan-cong')}>
                      Phân công
                    </Button>
                  )
                }
              >
                <ul className="flex flex-col gap-3 text-[13px]">
                  {staff.filter((s) => s.active).map((s) => (
                    <li key={s.id}>
                      <strong>{s.displayName}</strong>
                      <span className="block text-xs text-ink-secondary">
                        {s.role === 'TEACHER' ? 'Giáo viên chính' : 'Trợ giảng'} · từ {fmtDate(s.assignedFrom)}
                        {s.assignedTo ? ` đến ${fmtDate(s.assignedTo)}` : ''}
                      </span>
                    </li>
                  ))}
                </ul>
              </Card>
            </div>
          </div>
          {dlg.name && <ClassDialogs name={dlg.name} userId={dlg.userId} d={{ info, staff, members }} onClose={dlg.close} onNotice={setNotice} />}
          {asking && (
            <Confirm
              title="Đóng lớp?"
              body="Học viên đang học sẽ chuyển sang trạng thái Đã học xong, lớp không nhận thêm học viên và không sửa được phân công."
              busy={close.isPending}
              error={close.isError ? <WriteError error={close.error} /> : undefined}
              yes="Đóng lớp"
              onNo={() => {
                close.reset()
                setAsking(false)
              }}
              onYes={() => close.mutate(undefined, { onSuccess: () => setAsking(false) })}
            />
          )}
        </>
      )}
    </Gate>
  )
}
