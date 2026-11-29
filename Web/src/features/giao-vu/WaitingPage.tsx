import { useState } from 'react'
import { LoadMore, Loading, PageHead, RetryError, Section, inputCls, labelCls } from '../admin/ui'
import { btnPrimary } from '../teaching/ui'
import { fmtTime } from '../teaching/format'
import { useCourses, useWaiting, type WaitingRow } from './api'
import { PickClassDialog } from './PickClassDialog'
import { Empty, Row, Rows } from './ui'

// FR-CLS-03, Figma gv-wait: học viên đã mua khóa có lớp mà chưa có lớp; chờ lâu nhất đứng đầu (B10).
export function WaitingPage() {
  const [courseId, setCourseId] = useState('')
  const [pick, setPick] = useState<WaitingRow | null>(null)
  const courses = useCourses()
  const q = useWaiting(courseId)
  const rows = q.data?.pages.flatMap((p) => p.data) ?? []
  return (
    <>
      <PageHead kicker="Giáo vụ" title="Danh sách chờ xếp lớp" sub="Học viên đã mua khóa có lớp và chưa được xếp lớp." />
      <Section title="Bộ lọc">
        <label htmlFor="f-course" className={labelCls}>
          Khóa học
        </label>
        <select id="f-course" className={inputCls} value={courseId} onChange={(e) => setCourseId(e.target.value)}>
          <option value="">Tất cả khóa có lớp</option>
          {courses.data?.map((c) => (
            <option key={c.id} value={c.id}>
              {c.title}
            </option>
          ))}
        </select>
      </Section>
      <Section title="Học viên chờ xếp lớp">
        {q.isPending && <Loading />}
        {q.isError && <RetryError error={q.error} onRetry={() => q.refetch()} />}
        {q.data && rows.length === 0 && <Empty text="Không có học viên nào đang chờ xếp lớp." />}
        <Rows>
          {rows.map((w) => (
            <Row key={w.enrollmentId}>
              <span className="flex-1">
                <strong className="block font-black">{w.displayName}</strong>
                <span className="text-ink-secondary">{w.email}</span>
              </span>
              <span className="flex-1 font-semibold">{w.courseTitle}</span>
              <span className="flex-1 font-semibold text-ink-secondary">Mua lúc {fmtTime(w.purchasedAt)}</span>
              <button type="button" className={btnPrimary} onClick={() => setPick(w)} aria-label={`Xếp lớp cho ${w.displayName}`}>
                Xếp lớp
              </button>
            </Row>
          ))}
        </Rows>
        {q.hasNextPage && <LoadMore onClick={() => q.fetchNextPage()} busy={q.isFetchingNextPage} />}
      </Section>
      {pick && <PickClassDialog userId={pick.userId} courseId={pick.courseId} studentName={pick.displayName} onClose={() => setPick(null)} />}
    </>
  )
}
