import { useEffect, useState } from 'react'
import { Loading, RetryError } from '../admin/ui'
import { Button, DataTable, FilterBar, PageHeader, Pager, SearchInput, Select, useListParams } from '../../components/staff'
import { fmtTime } from '../teaching/format'
import { useCourses, useWaiting, type WaitingRow } from './api'
import { PickClassDialog } from './PickClassDialog'
import { Empty } from './ui'

const MAX_BULK = 50 // D-243
const box = 'size-5 accent-brand disabled:opacity-40'

// FR-CLS-03: học viên đã mua khóa có lớp mà chưa có lớp; chờ lâu nhất đứng đầu (B10).
export function WaitingPage() {
  const f = useListParams({ q: '', courseId: '' })
  const [picking, setPicking] = useState<WaitingRow[] | null>(null)
  // Lựa chọn theo userId, giữ khi phân trang và tìm kiếm; xóa khi đổi khóa lọc.
  const [chosen, setChosen] = useState<Map<number, WaitingRow>>(new Map())
  const [notice, setNotice] = useState('')
  const courses = useCourses()
  const q = useWaiting(f.params, f.page)
  const rows = q.data?.data ?? []
  useEffect(() => setChosen(new Map()), [f.params.courseId])
  const courseLock = chosen.size ? [...chosen.values()][0].courseId : null
  const full = chosen.size >= MAX_BULK
  const toggle = (w: WaitingRow) =>
    setChosen((m) => {
      const n = new Map(m)
      if (n.has(w.userId)) n.delete(w.userId)
      else n.set(w.userId, w)
      return n
    })
  // Lý do ô tích bị khóa (không có = chọn được).
  const blocked = (w: WaitingRow) =>
    chosen.has(w.userId) ? '' : courseLock != null && w.courseId !== courseLock ? 'Chỉ chọn được học viên cùng một khóa' : full ? `Tối đa ${MAX_BULK} học viên một lần` : ''
  const allOnPage = rows.length > 0 && rows.every((w) => chosen.has(w.userId))
  const togglePage = () =>
    setChosen((m) => {
      const n = new Map(m)
      if (allOnPage) rows.forEach((w) => n.delete(w.userId))
      else for (const w of rows) if (n.size < MAX_BULK) n.set(w.userId, w)
      return n
    })
  const filtered = !!f.params.courseId
  return (
    <div className={chosen.size ? 'pb-2' : ''}>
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
      {notice && (
        <p role="status" className="mb-3 rounded-[8px] bg-success-bg p-3 text-[13px] font-bold text-success-fg">
          {notice}
        </p>
      )}
      {rows.length > 0 &&
        (filtered ? (
          <label className="mb-2 flex min-h-11 items-center gap-2 text-[13px] font-bold md:min-h-9">
            <input type="checkbox" className={box} checked={allOnPage} onChange={togglePage} />
            Chọn hết trang
          </label>
        ) : (
          <p className="mb-2 text-[13px] text-ink-secondary">Chọn khóa học để xếp nhiều người cùng lúc.</p>
        ))}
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
            ...(filtered
              ? [
                  {
                    key: 'pick',
                    header: 'Chọn',
                    width: 'w-16',
                    render: (w: WaitingRow) => (
                      <input
                        type="checkbox"
                        className={box}
                        aria-label={`Chọn ${w.displayName}`}
                        title={blocked(w) || undefined}
                        disabled={!!blocked(w)}
                        checked={chosen.has(w.userId)}
                        onChange={() => toggle(w)}
                      />
                    ),
                  },
                ]
              : []),
            {
              key: 'student',
              header: 'Học viên',
              render: (w) => (
                <span>
                  <strong className="block">{w.displayName}</strong>
                  {w.completedClassName && (
                    <span className="mb-0.5 inline-block rounded-full bg-brand-soft px-2 py-0.5 text-xs font-bold text-brand-strong">Đã học xong lớp {w.completedClassName}</span>
                  )}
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
                <Button variant="ghost" onClick={() => setPicking([w])} aria-label={`Xếp lớp cho ${w.displayName}`}>
                  Xếp lớp ›
                </Button>
              ),
            },
          ]}
        />
      )}
      <Pager page={f.page} total={q.data?.total} busy={q.isPlaceholderData} onPage={f.setPage} />
      {picking && (
        <PickClassDialog
          students={picking.map((w) => ({ userId: w.userId, name: w.displayName }))}
          courseId={picking[0].courseId}
          onClose={() => setPicking(null)}
          onDone={({ count, className }) => {
            setNotice(`Đã xếp ${count} học viên vào lớp ${className}`)
            // Chỉ bỏ những người vừa xếp khỏi lựa chọn; xếp lẻ một dòng không làm mất các lựa chọn khác.
            const placed = new Set(picking.map((w) => w.userId))
            setChosen((m) => new Map([...m].filter(([id]) => !placed.has(id))))
            setPicking(null)
          }}
        />
      )}
      {chosen.size > 0 && (
        <div
          role="region"
          aria-label="Thao tác với học viên đã chọn"
          className="sticky bottom-0 z-20 mt-3 flex flex-wrap items-center gap-2 rounded-[8px] border border-line bg-surface px-3 py-2 text-[13px] font-bold shadow-2xl"
        >
          <span className="flex-1">
            Đã chọn {chosen.size} học viên
            {full && <span className="ml-1 font-normal text-ink-secondary">(đã đủ {MAX_BULK}, không chọn thêm được)</span>}
          </span>
          <Button onClick={() => setChosen(new Map())}>Bỏ chọn</Button>
          <Button variant="primary" onClick={() => setPicking([...chosen.values()])}>
            Xếp lớp cho {chosen.size} người
          </Button>
        </div>
      )}
    </div>
  )
}
