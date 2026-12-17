import { useState } from 'react'
import { PAGE_SIZE } from '../admin/api'
import { Loading, RetryError } from '../admin/ui'
import { Button, DataTable, FilterBar, PageHeader, Pager, SearchInput, Select, useListParams } from '../../components/staff'
import { fmtTime } from '../teaching/format'
import { useCourses, useWaiting, type WaitingRow } from './api'
import { PickClassDialog } from './PickClassDialog'
import { Empty } from './ui'

// FR-CLS-03: học viên đã mua khóa có lớp mà chưa có lớp; chờ lâu nhất đứng đầu (B10).
export function WaitingPage() {
  const f = useListParams({ q: '', courseId: '' })
  const [pick, setPick] = useState<WaitingRow | null>(null)
  const courses = useCourses()
  const q = useWaiting(f.params, f.page)
  const rows = q.data?.data ?? []
  return (
    <>
      <PageHeader title="Chờ xếp lớp" subtitle={q.data ? `${q.data.total ?? rows.length} học viên đã mua khóa, chưa có lớp` : 'Học viên đã mua khóa có lớp và chưa có lớp'} />
      <FilterBar>
        <SearchInput aria-label="Tên, tên đăng nhập hoặc email" placeholder="Tên, tên đăng nhập hoặc email" value={f.text} onChange={(e) => f.setText(e.target.value)} className="w-full sm:w-[260px]" />
        <Select aria-label="Khóa học" className="w-full sm:w-64" value={f.params.courseId} onChange={(e) => f.set('courseId', e.target.value)}>
          <option value="">Khóa học</option>
          {courses.data?.map((c) => (
            <option key={c.id} value={c.id}>
              {c.title}
            </option>
          ))}
        </Select>
      </FilterBar>
      {q.isPending && <Loading />}
      {q.isError && <RetryError error={q.error} onRetry={() => q.refetch()} />}
      {q.data && (
        <DataTable
          caption="Học viên chờ xếp lớp"
          rows={rows}
          rowKey={(w) => w.enrollmentId}
          twoLine
          empty={<Empty text={f.params.q ? 'Không tìm thấy học viên nào.' : 'Không có học viên nào đang chờ xếp lớp.'} />}
          columns={[
            {
              key: 'student',
              header: 'Học viên',
              render: (w) => (
                <span>
                  <strong className="block">{w.displayName}</strong>
                  <span className="text-xs font-normal text-ink-secondary">{w.email}</span>
                </span>
              ),
            },
            { key: 'course', header: 'Khóa học', render: (w) => w.courseTitle },
            { key: 'at', header: 'Mua lúc', render: (w) => fmtTime(w.purchasedAt) },
            {
              key: 'act',
              header: 'Thao tác',
              width: 'w-28',
              render: (w) => (
                <Button variant="primary" onClick={() => setPick(w)} aria-label={`Xếp lớp cho ${w.displayName}`}>
                  Xếp lớp
                </Button>
              ),
            },
          ]}
        />
      )}
      <Pager page={f.page} size={PAGE_SIZE} total={q.data?.total} busy={q.isPlaceholderData} onPage={f.setPage} />
      {pick && <PickClassDialog userId={pick.userId} courseId={pick.courseId} studentName={pick.displayName} onClose={() => setPick(null)} />}
    </>
  )
}
