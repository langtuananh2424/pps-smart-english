import { PAGE_SIZE } from '../admin/api'
import { Loading, RetryError } from '../admin/ui'
import { ButtonLink, DataTable, FilterBar, PageHeader, Pager, SearchInput, useListParams } from '../../components/staff'
import { useClassList } from './api'
import { classPath, Empty } from './ui'

// Chọn lớp đang mở để phân công người dạy.
export function TeachersPage() {
  const f = useListParams({ q: '' })
  const q = useClassList({ q: f.params.q, status: 'OPEN', courseId: '' }, f.page)
  const rows = q.data?.data ?? []
  return (
    <>
      <PageHeader title="Giáo viên" subtitle="Chọn lớp đang mở để phân công người dạy" />
      <FilterBar>
        <SearchInput aria-label="Tên lớp hoặc giáo viên" placeholder="Tên lớp hoặc giáo viên" value={f.text} onChange={(e) => f.setText(e.target.value)} className="w-full sm:w-[260px]" />
      </FilterBar>
      {q.isPending && <Loading />}
      {q.isError && <RetryError error={q.error} onRetry={() => q.refetch()} />}
      {q.data && (
        <DataTable
          caption="Lớp đang mở"
          rows={rows}
          rowKey={(c) => c.id}
          twoLine
          empty={<Empty text={f.params.q ? 'Không tìm thấy lớp nào.' : 'Chưa có lớp đang mở.'} />}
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
      <Pager page={f.page} size={PAGE_SIZE} total={q.data?.total} busy={q.isPlaceholderData} onPage={f.setPage} />
    </>
  )
}
