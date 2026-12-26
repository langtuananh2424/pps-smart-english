import { useState } from 'react'
import { DataTable, FilterBar, PageHeader, SearchInput } from '../../components/staff'
import { MIN_QUERY, useStudentSearch } from './studentsApi'
import { useDebounced } from './useDebounced'
import { Loading, RetryError } from './ui'

// FR-SUP-03: tra cứu học viên theo tên đăng nhập, email, tên hoặc mã đơn (student.view). Backend giới hạn 20 kết quả.
export function StudentsPage() {
  const [text, setText] = useState('')
  const q = useDebounced(text.trim())
  const search = useStudentSearch(q)
  const short = q.length < MIN_QUERY
  const note = (t: string) => <p className="font-semibold text-ink-secondary">{t}</p>

  return (
    <>
      <PageHeader title="Tra cứu học viên" subtitle="Tìm theo tên đăng nhập, email, tên hoặc mã đơn." />
      <FilterBar>
        <SearchInput aria-label="Tiêu chí" value={text} onChange={(e) => setText(e.target.value)} placeholder="Email, tên hoặc mã đơn" className="w-full sm:w-[260px]" />
        {short && <p className="text-xs text-ink-muted">Nhập ít nhất {MIN_QUERY} ký tự để tìm.</p>}
      </FilterBar>
      {short ? (
        note('Kết quả sẽ hiện ở đây.')
      ) : search.isPending ? (
        <Loading text="Đang tìm học viên…" />
      ) : search.isError ? (
        <RetryError error={search.error} onRetry={() => search.refetch()} title="Không thể tra cứu" />
      ) : (
        <DataTable
          caption="Kết quả tra cứu"
          rows={search.data}
          rowKey={(s) => s.id}
          rowHref={(s) => `/quan-tri/hoc-vien/${s.id}`}
          twoLine
          empty={note('Không tìm thấy học viên nào.')}
          columns={[
            {
              key: 'student',
              header: 'Học viên',
              render: (s) => (
                <span className="flex min-w-0 flex-col break-words leading-tight">
                  {s.displayName && <span>{s.displayName}</span>}
                  <span className="text-xs font-normal text-ink-secondary">@{s.username}{s.email && <> · <span>{s.email}</span></>}</span>
                </span>
              ),
            },
            { key: 'courses', header: 'Khóa', render: (s) => (s.courses.length ? s.courses.join(', ') : '—') },
          ]}
        />
      )}
    </>
  )
}
