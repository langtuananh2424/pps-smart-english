import { Link } from 'react-router'
import { DataTable, PageHeader, Status, staffIcon, type Column } from '../../components/staff'
import { useTeachingClasses, type TeachClass } from './api'
import { base, classPath, CLASS_STATUS, MODE_LABEL } from './format'
import { Gate } from './ui'

const columns: Column<TeachClass>[] = [
  {
    key: 'name',
    header: 'Lớp/khóa',
    render: (c) => (
      <span className="flex flex-col">
        <Link to={classPath(c.id)} aria-label={`Xem tiến độ lớp ${c.name}`} className="font-bold text-ink hover:text-brand-strong">{c.name}</Link>
        <span className="text-xs text-ink-secondary">{c.courseTitle}</span>
      </span>
    ),
  },
  { key: 'status', header: 'Trạng thái', render: (c) => <Status tone={c.status === 'CLOSED' ? 'neutral' : 'success'}>{CLASS_STATUS[c.status] ?? c.status}</Status> },
  { key: 'mode', header: 'Hình thức', render: (c) => MODE_LABEL[c.mode] },
  { key: 'size', header: 'Sĩ số', numeric: true, render: (c) => `${c.activeMembers}/${c.capacity}` },
  { key: 'avg', header: 'Tiến độ TB', numeric: true, render: (c) => (c.avgLessonPercent == null ? '—' : `${c.avgLessonPercent}%`) },
  {
    key: 'lag',
    header: 'Theo dõi',
    render: (c) =>
      c.laggingCount > 0 ? (
        <Link to={`${classPath(c.id)}?loc=tut-lai`} className="font-bold text-danger-fg underline">
          {c.laggingCount} học viên cần hỗ trợ
        </Link>
      ) : (
        'Ổn định'
      ),
  },
]

// #62, FR-CLS-05: lớp tôi được phân công (GET /teaching/classes). Mẫu LIST.
export function ClassesPage() {
  const q = useTeachingClasses()
  return (
    <>
      <PageHeader title="Lớp của tôi" subtitle={q.data ? `${q.data.length} lớp được phân công` : undefined} />
      <Gate q={q}>
        {(list) => (
          <DataTable
            caption="Lớp của tôi"
            columns={columns}
            rows={list}
            rowKey={(c) => c.id}
            rowMenuLabel={(c) => `Thao tác lớp ${c.name}`}
            rowMenu={(c) => [
              { label: 'Tiến độ', icon: staffIcon.preview, to: classPath(c.id) },
              { label: 'Lịch lớp', icon: staffIcon.calendar, to: `${base}/lich?lop=${c.id}` },
            ]}
            empty={<p className="font-semibold text-ink-secondary">Bạn chưa được phân công lớp nào.</p>}
          />
        )}
      </Gate>
    </>
  )
}
