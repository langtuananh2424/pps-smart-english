import { useState } from 'react'
import { Loading, RetryError } from '../admin/ui'
import { Button, DataTable, FilterBar, PageHeader, Select } from '../../components/staff'
import { fmtTime } from '../teaching/format'
import { useCourses, useWaiting, type WaitingRow } from './api'
import { PickClassDialog } from './PickClassDialog'
import { Empty, More } from './ui'

// FR-CLS-03: học viên đã mua khóa có lớp mà chưa có lớp; chờ lâu nhất đứng đầu (B10).
export function WaitingPage() {
  const [courseId, setCourseId] = useState('')
  const [pick, setPick] = useState<WaitingRow | null>(null)
  const courses = useCourses()
  const q = useWaiting(courseId)
  const rows = q.data?.pages.flatMap((p) => p.data) ?? []
  return (
    <>
      <PageHeader title="Chờ xếp lớp" subtitle={q.data ? `${rows.length}${q.hasNextPage ? '+' : ''} học viên đã mua khóa, chưa có lớp` : 'Học viên đã mua khóa có lớp và chưa có lớp'} />
      <FilterBar>
        <Select aria-label="Khóa học" className="w-full sm:w-64" value={courseId} onChange={(e) => setCourseId(e.target.value)}>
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
          empty={<Empty text="Không có học viên nào đang chờ xếp lớp." />}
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
      {q.hasNextPage && <More onClick={() => q.fetchNextPage()} busy={q.isFetchingNextPage} />}
      {pick && <PickClassDialog userId={pick.userId} courseId={pick.courseId} studentName={pick.displayName} onClose={() => setPick(null)} />}
    </>
  )
}
