import { useState } from 'react'
import { Button, DataTable, FilterBar, PageHeader, Pager, SearchInput, staffIcon, useListParams } from '../../../components/staff'
import { Loading, RetryError } from '../ui'
import { usePlacementSessions } from './api'
import { CopyButton } from './CopyLink'
import { SessionDialog } from './SessionDialog'
import { SessionState, sessionTitle, usesText } from './sessionCells'
import { vnFull } from './vnTime'

// FR-ADM-06 (D-263): ca thi = link làm bài và phòng họp (cms.manage).
export function PlacementSessionsPage() {
  const f = useListParams({ q: '' })
  const list = usePlacementSessions(f.params.q, f.page)
  const [creating, setCreating] = useState(false)

  return (
    <>
      <PageHeader
        title="Ca thi"
        subtitle="Giờ Việt Nam."
        actions={
          <Button variant="primary" icon={staffIcon.plus} onClick={() => setCreating(true)}>
            Tạo ca
          </Button>
        }
      />
      <FilterBar>
        <SearchInput aria-label="Tìm ca" value={f.text} onChange={(e) => f.setText(e.target.value)} placeholder="Tên ca hoặc đề" className="w-full sm:w-[320px]" />
      </FilterBar>
      {list.isPending ? (
        <Loading text="Đang tải ca thi…" />
      ) : list.isError ? (
        <RetryError error={list.error} onRetry={() => list.refetch()} title="Không thể tải ca thi" />
      ) : (
        <DataTable
          caption="Ca thi"
          rows={list.data.data}
          rowKey={(s) => s.id}
          rowHref={(s) => `/quan-tri/dau-vao/ca-thi/${s.id}`}
          twoLine
          empty={<p className="font-semibold text-ink-secondary">{f.params.q ? 'Không có ca nào khớp từ khóa.' : 'Chưa có ca thi.'}</p>}
          columns={[
            { key: 'name', header: 'Tên ca', render: (s) => <span className="whitespace-normal break-words font-bold">{sessionTitle(s.id, s.name)}</span> },
            { key: 'test', header: 'Đề', render: (s) => s.testTitle },
            { key: 'used', header: 'Số người', numeric: true, render: usesText },
            { key: 'expires', header: 'Hạn', render: (s) => vnFull(s.expiresAt) },
            { key: 'state', header: 'Trạng thái', render: (s) => <SessionState session={s} /> },
            { key: 'link', header: 'Link', render: (s) => (s.url ? <CopyButton url={s.url} name={sessionTitle(s.id, s.name)} /> : '—') },
          ]}
        />
      )}
      <Pager page={f.page} total={list.data?.total} busy={list.isPlaceholderData} onPage={f.setPage} />
      {creating && <SessionDialog session={null} onClose={() => setCreating(false)} />}
    </>
  )
}
