import { DataTable, PageHeader, Status } from '../../components/staff'
import { fmtTime } from '../teaching/format'
import { Gate, useNum } from '../teaching/ui'
import { useHistory } from './api'
import { classPath, Empty, GV, MEMBER_STATUS } from './ui'

const sub = 'block text-xs font-normal text-ink-secondary'

// Các lần xếp, chuyển, rút lớp của một học viên kèm người thực hiện.
export function HistoryPage() {
  const classId = useNum('id')
  const q = useHistory(useNum('userId'))
  return (
    <>
      <PageHeader
        breadcrumb={[{ label: 'Lớp học', to: `${GV}/lop` }, { label: 'Chi tiết lớp', to: classPath(classId) }, { label: 'Lịch sử' }]}
        title="Lịch sử xếp lớp"
        subtitle="Thay đổi theo thời gian của học viên"
      />
      <Gate q={q}>
        {(rows) => (
          <DataTable
            caption="Lịch sử xếp lớp"
            rows={rows}
            rowKey={(h) => `${h.classId}-${h.joinedAt}`}
            twoLine
            empty={<Empty text="Học viên chưa từng được xếp lớp." />}
            columns={[
              { key: 'class', header: 'Lớp', render: (h) => h.className },
              { key: 'status', header: 'Trạng thái', render: (h) => <Status tone={h.status === 'ACTIVE' ? 'success' : 'neutral'}>{MEMBER_STATUS[h.status] ?? h.status}</Status> },
              {
                key: 'in',
                header: 'Vào',
                render: (h) => (
                  <span>
                    {fmtTime(h.joinedAt)}
                    <span className={sub}>Người xếp vào: {h.joinedByName ?? '—'}</span>
                  </span>
                ),
              },
              {
                key: 'out',
                header: 'Rời',
                render: (h) => (
                  <span>
                    {h.leftAt ? fmtTime(h.leftAt) : 'Chưa rời lớp'}
                    <span className={sub}>Người chuyển đi/rút: {h.leftByName ?? '—'}</span>
                  </span>
                ),
              },
            ]}
          />
        )}
      </Gate>
    </>
  )
}
