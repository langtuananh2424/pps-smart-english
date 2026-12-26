import { useEffect } from 'react'
import { Loading, RetryError } from '../admin/ui'
import { DataTable, FilterBar, PageHeader, Pager, SearchInput, Select, useListParams } from '../../components/staff'
import { useTeacherRoster } from './api'
import { Empty, fmtSlots } from './ui'

const ROLE_LABEL = { TEACHER: 'Giáo viên', ASSISTANT: 'Trợ giảng' } as const
const ROLE_IN_CLASS = { TEACHER: 'chính', ASSISTANT: 'trợ giảng' } as const

// FR-CLS-09 (D-245): người dạy, lớp đang phụ trách, tải tuần này và khung giờ dạy; chỉ xem, phân công làm ở lớp.
export function TeachersPage() {
  const f = useListParams({ q: '', role: '' })
  const set = f.set
  const role = f.params.role === 'TEACHER' || f.params.role === 'ASSISTANT' ? f.params.role : ''
  // Vai trò sai trên URL thì bỏ đi, không gửi lên máy chủ.
  useEffect(() => {
    if (f.params.role && !role) set('role', '')
  }, [f.params.role, role, set])
  const q = useTeacherRoster({ q: f.params.q, role }, f.page)
  const rows = q.data?.data ?? []
  const filtered = !!(f.params.q || role)
  return (
    <>
      <PageHeader title="Giáo viên" subtitle="Người dạy, lớp đang phụ trách và lịch dạy" />
      <FilterBar>
        <SearchInput aria-label="Tên người dạy" placeholder="Tên người dạy" value={f.text} onChange={(e) => f.setText(e.target.value)} className="w-full sm:w-[260px]" />
        <Select aria-label="Vai trò" className="w-full sm:w-44" value={role} onChange={(e) => f.set('role', e.target.value)}>
          <option value="">Tất cả</option>
          <option value="TEACHER">Giáo viên</option>
          <option value="ASSISTANT">Trợ giảng</option>
        </Select>
      </FilterBar>
      {q.isPending && <Loading />}
      {q.isError && <RetryError error={q.error} onRetry={() => q.refetch()} />}
      {q.data && (
        <DataTable
          caption="Người dạy"
          rows={rows}
          rowKey={(t) => t.userId}
          rowHref={(t) => `/giao-vu/lich?gv=${t.userId}`}
          rowHint={() => 'Xem lịch dạy'}
          twoLine
          empty={<Empty text={filtered ? 'Không tìm thấy người dạy nào.' : 'Chưa có giáo viên hay trợ giảng nào'} />}
          columns={[
            {
              key: 'name',
              header: 'Người dạy',
              render: (t) => (
                <span>
                  <span className="block">{t.displayName}</span>
                  <span className="text-xs font-normal text-ink-secondary">
                    {t.username} · {t.roles.map((r) => ROLE_LABEL[r]).join(', ')}
                  </span>
                </span>
              ),
            },
            {
              key: 'classes',
              header: 'Lớp đang phụ trách',
              render: (t) =>
                t.classes.length ? (
                  <ul className="m-0 list-none p-0">
                    {t.classes.map((c) => (
                      <li key={`${c.classId}-${c.role}`}>
                        {c.name} ({ROLE_IN_CLASS[c.role]})
                      </li>
                    ))}
                  </ul>
                ) : (
                  'Chưa phụ trách lớp nào'
                ),
            },
            { key: 'week', header: 'Buổi tuần này', render: (t) => t.sessionsThisWeek },
            { key: 'slots', header: 'Khung giờ dạy', render: (t) => fmtSlots(t.weeklySlots) },
          ]}
        />
      )}
      <Pager page={f.page} total={q.data?.total} busy={q.isPlaceholderData} onPage={f.setPage} />
    </>
  )
}
