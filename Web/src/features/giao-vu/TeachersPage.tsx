import { Link } from 'react-router'
import { LoadMore, Loading, PageHead, RetryError, Section } from '../admin/ui'
import { useOpenClasses } from './api'
import { classPath, Empty, linkBtn, Row, Rows } from './ui'

// Nav "Giáo viên" (Figma gv-staff): chọn lớp đang mở để phân công người dạy.
export function TeachersPage() {
  const q = useOpenClasses('')
  const rows = q.data?.pages.flatMap((p) => p.data) ?? []
  return (
    <>
      <PageHead kicker="Giáo vụ" title="Phân công giáo viên và trợ giảng" sub="Chọn lớp đang mở để phân công người dạy." />
      <Section title="Lớp đang mở">
        {q.isPending && <Loading />}
        {q.isError && <RetryError error={q.error} onRetry={() => q.refetch()} />}
        {q.data && rows.length === 0 && <Empty text="Chưa có lớp đang mở." />}
        <Rows>
          {rows.map((c) => (
            <Row key={c.id}>
              <span className="flex-[2]">
                <strong className="block font-black">{c.name}</strong>
                <span className="text-ink-secondary">{c.courseTitle}</span>
              </span>
              <span className="flex-1 font-semibold">{c.teacher?.displayName ?? 'Chưa có giáo viên'}</span>
              <Link to={classPath(c.id, '/phan-cong')} aria-label={`Phân công lớp ${c.name}`} className={linkBtn}>
                Phân công
              </Link>
            </Row>
          ))}
        </Rows>
        {q.hasNextPage && <LoadMore onClick={() => q.fetchNextPage()} busy={q.isFetchingNextPage} />}
      </Section>
    </>
  )
}
