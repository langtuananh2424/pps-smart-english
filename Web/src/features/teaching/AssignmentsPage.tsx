import { Link } from 'react-router'
import { DataTable, PageHeader, Status, staffIcon, ButtonLink, type Column } from '../../components/staff'
import { useClassAssignments, useClassDetail, useTeachingClasses, type TeachAssignment } from './api'
import { asgState, asgTitle, base, classPath, fmtTime, num } from './format'
import { Gate, useNum } from './ui'

const columns = (classId: number): Column<TeachAssignment>[] => [
  {
    key: 'title',
    header: 'Bài',
    render: (a) => (
      <Link to={classPath(classId, `/bai-giao/${a.id}`)} aria-label={`Xem chi tiết ${asgTitle(a)}`} className="font-bold text-ink hover:text-brand-strong">
        {asgTitle(a)}
      </Link>
    ),
  },
  { key: 'due', header: 'Hạn nộp', render: (a) => fmtTime(a.dueAt) },
  {
    key: 'submitted',
    header: 'Đã nộp',
    numeric: true,
    render: (a) => (
      <>
        {a.submitted == null ? '—' : `${a.submitted}/${num(a.recipients)}`}
        {(a.notPassed ?? 0) > 0 && <span className="block text-xs font-bold text-danger-fg">{a.notPassed} chưa đạt</span>}
      </>
    ),
  },
  {
    key: 'status',
    header: 'Trạng thái',
    render: (a) => {
      const st = asgState(a)
      return <Status tone={st.danger ? 'neutral' : 'success'}>{st.label}</Status>
    },
  },
]

function AssignmentTable({ classId, list }: { classId: number; list: TeachAssignment[] }) {
  return (
    <DataTable
      caption="Bài đã giao"
      columns={columns(classId)}
      rows={list}
      rowKey={(a) => a.id}
      empty={<p className="font-semibold text-ink-secondary">Chưa giao bài nào.</p>}
    />
  )
}

function ClassBlock({ id, name }: { id: number; name: string }) {
  const q = useClassAssignments(id)
  return (
    <section>
      <h2 className="mb-2 text-[14px] font-bold text-ink">{name}</h2>
      <Gate q={q}>{(list) => <AssignmentTable classId={id} list={list} />}</Gate>
    </section>
  )
}

// #61, FR-ASG-04: bài đã giao của một lớp.
export function ClassAssignmentsPage() {
  const classId = useNum('classId')
  const detail = useClassDetail(classId)
  const q = useClassAssignments(classId)
  const name = detail.data?.info.name
  return (
    <>
      <PageHeader
        title="Bài đã giao"
        subtitle={q.data ? `${name ? `${name} · ` : ''}${q.data.length} bài` : name}
        breadcrumb={[{ label: 'Lớp của tôi', to: base }, { label: name ?? 'Lớp', to: classPath(classId) }, { label: 'Bài đã giao' }]}
        actions={<ButtonLink to={classPath(classId, '/giao-bai')} variant="primary" icon={staffIcon.plus}>Giao bài</ButtonLink>}
      />
      <Gate q={q}>{(list) => <AssignmentTable classId={classId} list={list} />}</Gate>
    </>
  )
}

// Mọi lớp của tôi, nhóm theo lớp.
// shortcut: mỗi lớp một truy vấn (số lớp của một giáo viên nhỏ); gộp thành API riêng khi có giáo viên dạy hàng chục lớp.
export function AllAssignmentsPage() {
  const q = useTeachingClasses()
  return (
    <>
      <PageHeader title="Bài đã giao" subtitle="Bài đã giao ở các lớp bạn phụ trách" />
      <Gate q={q}>{(list) => (list.length === 0 ? <p className="font-semibold text-ink-secondary">Bạn chưa được phân công lớp nào.</p> : list.map((c) => <ClassBlock key={c.id} id={c.id} name={c.name} />))}</Gate>
    </>
  )
}
