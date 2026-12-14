import { Loading, RetryError } from '../admin/ui'
import { ButtonLink, DataTable, PageHeader } from '../../components/staff'
import { useOpenClasses } from './api'
import { classPath, Empty, More } from './ui'

// Chọn lớp đang mở để phân công người dạy.
export function TeachersPage() {
  const q = useOpenClasses('')
  const rows = q.data?.pages.flatMap((p) => p.data) ?? []
  return (
    <>
      <PageHeader title="Giáo viên" subtitle="Chọn lớp đang mở để phân công người dạy" />
      {q.isPending && <Loading />}
      {q.isError && <RetryError error={q.error} onRetry={() => q.refetch()} />}
      {q.data && (
        <DataTable
          caption="Lớp đang mở"
          rows={rows}
          rowKey={(c) => c.id}
          twoLine
          empty={<Empty text="Chưa có lớp đang mở." />}
          columns={[
            {
              key: 'name',
              header: 'Lớp',
              render: (c) => (
                <span>
                  <span className="block font-bold">{c.name}</span>
                  <span className="text-xs text-ink-secondary">{c.courseTitle}</span>
                </span>
              ),
            },
            { key: 'teacher', header: 'Giáo viên', render: (c) => c.teacher?.displayName ?? 'Chưa có' },
            {
              key: 'act',
              header: 'Thao tác',
              width: 'w-32',
              render: (c) => (
                <ButtonLink to={classPath(c.id, '/phan-cong')} aria-label={`Phân công lớp ${c.name}`}>
                  Phân công
                </ButtonLink>
              ),
            },
          ]}
        />
      )}
      {q.hasNextPage && <More onClick={() => q.fetchNextPage()} busy={q.isFetchingNextPage} />}
    </>
  )
}
