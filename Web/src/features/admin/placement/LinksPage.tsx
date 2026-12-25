import { useState } from 'react'
import { Button, DataTable, FilterBar, PageHeader, SearchInput, Status, staffIcon, useListParams, Pager } from '../../../components/staff'
import { Loading, RetryError } from '../ui'
import { placementWrites, usePlacementLinks, usePlacementWrite, type PlacementLink } from './api'
import { ConfirmDialog } from './ConfirmDialog'
import { LinkDialog } from './LinkDialog'
import { vnFull } from './vnTime'

export const usesText = (l: PlacementLink) => `${l.usedCount}/${l.maxUses || 'không giới hạn'}`
export function LinkState({ link: l }: { link: PlacementLink }) {
  if (l.revokedAt) return <Status tone="danger">Đã thu hồi</Status>
  if (Date.parse(l.expiresAt) <= Date.now()) return <Status tone="neutral">Hết hạn</Status>
  if (l.maxUses > 0 && l.usedCount >= l.maxUses) return <Status tone="warning">Hết lượt</Status>
  return <Status tone="success">Đang dùng được</Status>
}

export function RevokeDialog({ link, onClose }: { link: PlacementLink; onClose: () => void }) {
  const write = usePlacementWrite()
  return (
    <ConfirmDialog
      title="Thu hồi link?"
      subtitle={`${link.testTitle} · đã dùng ${usesText(link)}`}
      confirmLabel="Thu hồi"
      busy={write.isPending}
      error={write.error}
      onClose={onClose}
      onConfirm={() => write.mutate(() => placementWrites.revokeLink(link.id), { onSuccess: onClose })}
    >
      Không ai bắt đầu bài mới bằng link này được nữa. Người đã bắt đầu vẫn làm tiếp.
    </ConfirmDialog>
  )
}

// FR-ADM-06 (D-262): link làm bài đủ kỹ năng (cms.manage).
export function PlacementLinksPage() {
  const f = useListParams({ q: '' })
  const list = usePlacementLinks(f.params.q, f.page)
  const [creating, setCreating] = useState(false)
  const [revoking, setRevoking] = useState<PlacementLink | null>(null)

  return (
    <>
      <PageHeader
        title="Link đầu vào"
        subtitle="Người có link làm được đủ kỹ năng."
        actions={
          <Button variant="primary" icon={staffIcon.plus} onClick={() => setCreating(true)}>
            Tạo link
          </Button>
        }
      />
      <FilterBar>
        <SearchInput aria-label="Tìm link" value={f.text} onChange={(e) => f.setText(e.target.value)} placeholder="Tên đề hoặc ghi chú" className="w-full sm:w-[320px]" />
      </FilterBar>
      {list.isPending ? (
        <Loading text="Đang tải link…" />
      ) : list.isError ? (
        <RetryError error={list.error} onRetry={() => list.refetch()} title="Không thể tải link" />
      ) : (
        <DataTable
          caption="Link đầu vào"
          rows={list.data.data}
          rowKey={(l) => l.id}
          rowHref={(l) => `/quan-tri/dau-vao/link/${l.id}`}
          twoLine
          empty={<p className="font-semibold text-ink-secondary">{f.params.q ? 'Không có link nào khớp từ khóa.' : 'Chưa có link nào.'}</p>}
          rowMenuLabel={(l) => `Thao tác link ${l.id}`}
          rowMenu={(l) => [
            { label: 'Xem', icon: staffIcon.preview, to: `/quan-tri/dau-vao/link/${l.id}` },
            ...(l.revokedAt ? [] : [{ label: 'Thu hồi', icon: staffIcon.delete, danger: true, onSelect: () => setRevoking(l) }]),
          ]}
          columns={[
            {
              key: 'test',
              header: 'Đề',
              render: (l) => (
                <span className="flex min-w-0 flex-col leading-tight">
                  <span className="whitespace-normal break-words font-bold text-ink">{l.testTitle}</span>
                  {l.note && <span className="max-w-[220px] truncate text-xs text-ink-secondary md:max-w-[360px]">{l.note}</span>}
                </span>
              ),
            },
            { key: 'used', header: 'Đã dùng', numeric: true, render: usesText },
            { key: 'expires', header: 'Hết hạn', render: (l) => vnFull(l.expiresAt) },
            { key: 'state', header: 'Trạng thái', render: (l) => <LinkState link={l} /> },
          ]}
        />
      )}
      <Pager page={f.page} total={list.data?.total} busy={list.isPlaceholderData} onPage={f.setPage} />
      {creating && <LinkDialog onClose={() => setCreating(false)} />}
      {revoking && <RevokeDialog link={revoking} onClose={() => setRevoking(null)} />}
    </>
  )
}
