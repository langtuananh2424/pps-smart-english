import { DataTable, FilterBar, PageHeader, Pager, SearchInput, Select, useListParams } from '../../../components/staff'
import { Loading, RetryError } from '../ui'
import { usePlacementResultTests, usePlacementRows, useResultLinks, useSessionOptions } from './api'
import { ATTEMPT_STATE, AttemptStatus, linkName, NO_NAME, scoreText } from './cells'
import { sessionLabel, vnFull } from './vnTime'

// FR-ADM-06 (D-262): các lượt làm kiểm tra đầu vào, mới nhất trước; số điện thoại đã che ở máy chủ.
export function PlacementResultsPage() {
  const f = useListParams({ q: '', testId: '', sessionId: '', linkId: '', status: '' })
  const set = (k: 'testId' | 'sessionId' | 'linkId' | 'status') => (e: { target: { value: string } }) => f.set(k, e.target.value)
  const list = usePlacementRows(f.params, f.page)
  const tests = usePlacementResultTests()
  const sessions = useSessionOptions()
  const links = useResultLinks()
  const rows = list.data?.data ?? []

  return (
    <>
      <PageHeader title="Kết quả đầu vào" subtitle="Lượt mới nhất trước." />
      <FilterBar>
        <SearchInput aria-label="Tìm người làm" value={f.text} onChange={(e) => f.setText(e.target.value)} placeholder="Tên hoặc số điện thoại" className="w-full sm:w-[210px]" />
        <Select aria-label="Đề" value={f.params.testId} onChange={set('testId')} className="w-full sm:w-44">
          <option value="">Đề</option>
          {tests.data?.map((t) => <option key={t.id} value={t.id}>{t.title}</option>)}
        </Select>
        <Select aria-label="Ca thi Nói" value={f.params.sessionId} onChange={set('sessionId')} className="w-full sm:w-44">
          <option value="">Ca thi Nói</option>
          {sessions.data?.map((s) => <option key={s.id} value={s.id}>{sessionLabel(s)}</option>)}
          {sessions.data && f.params.sessionId && !sessions.data.some((s) => String(s.id) === f.params.sessionId) && <option value={f.params.sessionId}>Ca #{f.params.sessionId}</option>}
        </Select>
        <Select aria-label="Link" value={f.params.linkId} onChange={set('linkId')} className="w-full sm:w-44">
          <option value="">Link</option>
          {links.data?.map((l) => <option key={l.id} value={l.id}>{`${linkName(l)} · ${l.testTitle}`}</option>)}
          {links.data && f.params.linkId && !links.data.some((l) => String(l.id) === f.params.linkId) && <option value={f.params.linkId}>Link #{f.params.linkId}</option>}
        </Select>
        <Select aria-label="Trạng thái" value={f.params.status} onChange={set('status')} className="w-full sm:w-44">
          <option value="">Trạng thái</option>
          {Object.entries(ATTEMPT_STATE).map(([value, s]) => <option key={value} value={value}>{s.label}</option>)}
        </Select>
      </FilterBar>

      {list.isPending ? (
        <Loading text="Đang tải kết quả…" />
      ) : list.isError ? (
        <RetryError error={list.error} onRetry={() => list.refetch()} title="Không thể tải kết quả" />
      ) : (
        <DataTable
          caption="Kết quả đầu vào"
          rows={rows}
          rowKey={(r) => r.id}
          rowHref={(r) => `/quan-tri/dau-vao/ket-qua/${r.id}`}
          twoLine
          empty={<p className="font-semibold text-ink-secondary">Không có lượt làm nào khớp bộ lọc.</p>}
          columns={[
            {
              key: 'who',
              header: 'Người làm',
              render: (r) => (
                <span className="flex min-w-0 flex-col leading-tight">
                  <span className="whitespace-normal break-words font-bold text-ink">{r.fullName || NO_NAME}</span>
                  <span className="flex items-center gap-2 text-xs font-medium text-ink-secondary">
                    {r.phoneMasked}
                    {!r.guest && <span className="rounded-full bg-brand-soft px-2 font-bold text-brand-ink">Học viên</span>}
                  </span>
                </span>
              ),
            },
            {
              key: 'test',
              header: 'Đề',
              render: (r) => (
                <span className="flex min-w-0 flex-col text-right leading-tight md:text-left">
                  <span>{r.testTitle}</span>
                  {r.link && <span className="max-w-[220px] truncate text-xs text-ink-secondary md:max-w-[280px]">{linkName(r.link)}</span>}
                </span>
              ),
            },
            { key: 'score', header: 'Kết quả', render: (r) => scoreText(r.overallBand, r.overallLevel) },
            { key: 'status', header: 'Trạng thái', render: (r) => <AttemptStatus status={r.status} /> },
            { key: 'started', header: 'Bắt đầu', render: (r) => vnFull(r.startedAt) },
          ]}
        />
      )}
      <Pager page={f.page} total={list.data?.total} busy={list.isPlaceholderData} onPage={f.setPage} />
    </>
  )
}
