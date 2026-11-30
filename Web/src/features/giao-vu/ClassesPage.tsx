import { useState } from 'react'
import { Link } from 'react-router'
import { LoadMore, Loading, PageHead, RetryError, Section, btnPrimary, inputCls, labelCls } from '../admin/ui'
import { CLASS_STATUS, MODE_LABEL } from '../teaching/format'
import { Pill } from '../teaching/ui'
import { useClassList, useCourses } from './api'
import { classPath, Empty, GV, isFull, linkBtn, Row, Rows } from './ui'

const TABS = [
  ['OPEN', 'Đang mở'],
  ['CLOSED', 'Đã đóng'],
] as const

// FR-CLS-01, Figma gv-list: lớp theo tab trạng thái, lọc theo khóa.
export function ClassesPage() {
  const [status, setStatus] = useState<string>('OPEN')
  const [courseId, setCourseId] = useState('')
  const courses = useCourses()
  const q = useClassList({ status, courseId })
  const rows = q.data?.pages.flatMap((p) => p.data) ?? []
  return (
    <>
      <PageHead kicker="Giáo vụ" title="Quản lý lớp học" sub="Xem lớp đang mở, sĩ số và người phụ trách." />
      <div className="flex flex-wrap items-center gap-2">
        {TABS.map(([v, l]) => (
          <button
            key={v}
            type="button"
            aria-pressed={status === v}
            onClick={() => setStatus(v)}
            className={`min-h-11 rounded-md border px-3.5 font-extrabold ${status === v ? 'border-brand bg-subtle text-ink' : 'border-line-brand bg-surface text-ink-secondary'}`}
          >
            {l}
          </button>
        ))}
        <Link to={`${GV}/nguong`} className={`${linkBtn} ml-auto`}>
          Ngưỡng theo dõi
        </Link>
        <Link to={`${GV}/lop/moi`} className={btnPrimary}>
          Tạo lớp
        </Link>
      </div>
      <div className="flex flex-col gap-2 md:max-w-sm">
        <label htmlFor="f-course" className={labelCls}>
          Khóa học
        </label>
        <select id="f-course" className={inputCls} value={courseId} onChange={(e) => setCourseId(e.target.value)}>
          <option value="">Tất cả khóa</option>
          {courses.data?.map((c) => (
            <option key={c.id} value={c.id}>
              {c.title}
            </option>
          ))}
        </select>
      </div>
      <Section title="Lớp học">
        {q.isPending && <Loading />}
        {q.isError && <RetryError error={q.error} onRetry={() => q.refetch()} />}
        {q.data && rows.length === 0 && <Empty text="Chưa có lớp nào." />}
        <Rows>
          {rows.map((c) => (
            <Row key={c.id}>
              <span className="flex-[2]">
                <strong className="block font-black">{c.name}</strong>
                <span className="text-ink-secondary">{c.courseTitle}</span>
              </span>
              <span className="flex-1 font-semibold text-ink-secondary">{MODE_LABEL[c.mode]}</span>
              <span className="flex-1 font-semibold">
                {c.activeMembers}/{c.capacity} {isFull(c) && c.status === 'OPEN' && <Pill>Đủ sĩ số</Pill>}
              </span>
              <span className="flex-1 font-semibold text-ink-secondary">{c.teacher?.displayName ?? 'Chưa có giáo viên'}</span>
              <span className="flex-1">
                <Pill danger={c.status === 'CLOSED'}>{CLASS_STATUS[c.status] ?? c.status}</Pill>
              </span>
              <Link to={classPath(c.id)} aria-label={`Xem chi tiết ${c.name}`} className={linkBtn}>
                Xem chi tiết
              </Link>
            </Row>
          ))}
        </Rows>
        {q.hasNextPage && <LoadMore onClick={() => q.fetchNextPage()} busy={q.isFetchingNextPage} />}
      </Section>
    </>
  )
}
