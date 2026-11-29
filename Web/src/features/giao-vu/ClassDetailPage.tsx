import { useState } from 'react'
import { Link } from 'react-router'
import { PageHead, Section, WriteError } from '../admin/ui'
import { CLASS_STATUS, MODE_LABEL } from '../teaching/format'
import { btnOutline, Confirm, Gate, Pill, useNum } from '../teaching/ui'
import { useCloseClass, useDetail } from './api'
import { MembersSection } from './MembersSection'
import { BackLink, classPath, fmtDate, GV, linkBtn } from './ui'

// FR-CLS-01..04, Figma gv-close: thông tin lớp, người dạy, học viên đang học; đóng lớp có xác nhận.
export function ClassDetailPage() {
  const id = useNum('id')
  const q = useDetail(id)
  const close = useCloseClass(id)
  const [asking, setAsking] = useState(false)
  return (
    <Gate q={q}>
      {({ info, staff, members }) => (
        <>
          <BackLink to={`${GV}/lop`}>Về danh sách lớp</BackLink>
          <PageHead kicker="Giáo vụ" title={info.name} sub={info.courseTitle} />
          <Section title="Thông tin lớp">
            <p className="font-semibold">
              {MODE_LABEL[info.mode]} · {fmtDate(info.startsOn)} - {fmtDate(info.endsOn)} · Sĩ số {info.activeMembers}/{info.capacity}{' '}
              <Pill danger={info.status === 'CLOSED'}>{CLASS_STATUS[info.status] ?? info.status}</Pill>
            </p>
            {info.status === 'OPEN' && (
              <div className="flex flex-wrap items-center gap-2">
                <Link to={classPath(id, '/sua')} className={btnOutline}>
                  Sửa lớp
                </Link>
                <Link to={classPath(id, '/kem')} className={btnOutline}>
                  Tạo buổi kèm 1-1
                </Link>
                <button type="button" className={btnOutline} onClick={() => setAsking(true)}>
                  Đóng lớp
                </button>
              </div>
            )}
            <Link to={`${GV}/lich?classId=${id}`} className={linkBtn}>
              Xem lịch lớp
            </Link>
          </Section>
          <Section title="Người dạy">
            <ul className="flex flex-col gap-1.5 font-semibold">
              {staff.filter((s) => s.active).map((s) => (
                <li key={s.id}>
                  <strong>{s.role === 'TEACHER' ? 'Giáo viên chính' : 'Trợ giảng'}:</strong> {s.displayName} · từ {fmtDate(s.assignedFrom)}
                  {s.assignedTo ? ` đến ${fmtDate(s.assignedTo)}` : ''}
                </li>
              ))}
            </ul>
            {info.status === 'OPEN' && (
              <Link to={classPath(id, '/phan-cong')} className={linkBtn}>
                Phân công giáo viên và trợ giảng
              </Link>
            )}
          </Section>
          <MembersSection info={info} members={members ?? []} />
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

