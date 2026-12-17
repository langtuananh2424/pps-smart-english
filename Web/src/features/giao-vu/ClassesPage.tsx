import { PAGE_SIZE } from '../admin/api'
import { Loading, RetryError } from '../admin/ui'
import { ButtonLink, DataTable, FilterBar, PageHeader, Pager, SearchInput, Select, Status, staffIcon, useListParams } from '../../components/staff'
import { CLASS_STATUS, MODE_LABEL } from '../teaching/format'
import { useClassList, useCourses } from './api'
import { classPath, Empty, GV, isFull } from './ui'

const TABS = [
  ['OPEN', 'Đang mở'],
  ['CLOSED', 'Đã đóng'],
] as const

// FR-CLS-01: lớp theo trạng thái, lọc theo khóa, tìm theo tên lớp hoặc giáo viên.
export function ClassesPage() {
  const f = useListParams({ q: '', status: 'OPEN', courseId: '' })
  const { status, courseId } = f.params
  const courses = useCourses()
  const q = useClassList(f.params, f.page)
  const rows = q.data?.data ?? []
  return (
    <>
      <PageHeader
        title="Lớp học"
        subtitle="Lớp, sĩ số và người phụ trách"
        actions={
          <>
            <ButtonLink to={`${GV}/nguong`} variant="ghost">
              Ngưỡng theo dõi
            </ButtonLink>
            <ButtonLink to={`${GV}/lop/moi`} variant="primary" icon={staffIcon.plus}>
              Tạo lớp
            </ButtonLink>
          </>
        }
      />
      <FilterBar>
        <div className="inline-flex rounded-[8px] border border-line bg-surface p-0.5">
          {TABS.map(([v, l]) => (
            <button
              key={v}
              type="button"
              aria-pressed={status === v}
              onClick={() => f.set('status', v)}
              className={`min-h-11 rounded-[6px] px-3 text-[13px] font-bold focus-visible:outline-2 focus-visible:outline-brand md:min-h-8 ${status === v ? 'bg-subtle text-brand-strong' : 'text-ink-secondary'}`}
            >
              {l}
            </button>
          ))}
        </div>
        <SearchInput aria-label="Tên lớp hoặc giáo viên" placeholder="Tên lớp hoặc giáo viên" value={f.text} onChange={(e) => f.setText(e.target.value)} className="w-full sm:w-[260px]" />
        <Select aria-label="Khóa học" className="w-full sm:w-64" value={courseId} onChange={(e) => f.set('courseId', e.target.value)}>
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
          caption="Lớp học"
          rows={rows}
          rowKey={(c) => c.id}
          rowHref={(c) => classPath(c.id)}
          twoLine
          empty={<Empty text={f.params.q ? 'Không tìm thấy lớp nào.' : 'Chưa có lớp nào.'} />}
          columns={[
            {
              key: 'name',
              header: 'Lớp',
              render: (c) => (
                <span>
                  <span className="block">{c.name}</span>
                  <span className="text-xs font-normal text-ink-secondary">{c.courseTitle}</span>
                </span>
              ),
            },
            { key: 'mode', header: 'Hình thức', render: (c) => MODE_LABEL[c.mode] },
            {
              key: 'size',
              header: 'Sĩ số',
              render: (c) => (
                <span className="inline-flex items-center gap-2">
                  {c.activeMembers}/{c.capacity}
                  {isFull(c) && c.status === 'OPEN' && <Status tone="warning">Đủ sĩ số</Status>}
                </span>
              ),
            },
            { key: 'teacher', header: 'Giáo viên', render: (c) => c.teacher?.displayName ?? 'Chưa có' },
            { key: 'status', header: 'Trạng thái', render: (c) => <Status tone={c.status === 'CLOSED' ? 'neutral' : 'success'}>{CLASS_STATUS[c.status] ?? c.status}</Status> },
          ]}
        />
      )}
      <Pager page={f.page} size={PAGE_SIZE} total={q.data?.total} busy={q.isPlaceholderData} onPage={f.setPage} />
    </>
  )
}
