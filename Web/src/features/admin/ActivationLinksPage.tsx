import { useState } from 'react'
import { Button, DataTable, FilterBar, PageHeader, Pager, SearchInput, Status, staffIcon, useListParams, type StatusTone } from '../../components/staff'
import { PAGE_SIZE } from './api'
import { commerceWrites, linkState, useActivationLinks, useCommerceWrite, type ActivationLink, type LinkState } from './commerceApi'
import { LinkCreateDialog } from './LinkCreateDialog'
import { ReasonConfirmDialog } from './ReasonConfirmDialog'
import { fmtTime, Loading, RetryError } from './ui'

const STATE: Record<LinkState, { label: string; tone: StatusTone }> = {
  ACTIVE: { label: 'Đang dùng được', tone: 'success' },
  USED_UP: { label: 'Hết lượt', tone: 'warning' },
  EXPIRED: { label: 'Hết hạn', tone: 'neutral' },
  REVOKED: { label: 'Đã thu hồi', tone: 'danger' },
}
export const LinkStatus = ({ link }: { link: ActivationLink }) => {
  const s = STATE[linkState(link)]
  return <Status tone={s.tone}>{s.label}</Status>
}

// Thu hồi dùng chung cho danh sách và chi tiết: quyền đã cấp giữ nguyên, chỉ chặn lượt dùng mới.
export function RevokeLinkDialog({ link, onClose, onDone }: { link: ActivationLink; onClose: () => void; onDone: () => void }) {
  const revoke = useCommerceWrite<{ id: number; revokedAt: string }>()
  return (
    <ReasonConfirmDialog
      title="Thu hồi link kích hoạt?"
      subtitle={`${link.productName} · đã dùng ${link.usedCount}/${link.maxUses}`}
      danger
      consequence="Không ai dùng được link này nữa và không mở lại được. Người đã kích hoạt vẫn giữ gói đã nhận."
      confirmLabel="Thu hồi link"
      busy={revoke.isPending}
      error={revoke.error}
      onClose={onClose}
      onConfirm={(reason) => revoke.mutate(() => commerceWrites.revokeLink(link.id, reason), { onSuccess: onDone })}
    />
  )
}

// FR-COM-04: danh sách link kích hoạt, mới nhất trước (activation.manage).
export function ActivationLinksPage() {
  const f = useListParams({ q: '' })
  const list = useActivationLinks(f.params.q, f.page)
  const rows = list.data?.data ?? []
  const [creating, setCreating] = useState(false)
  const [revoking, setRevoking] = useState<ActivationLink | null>(null)
  const [notice, setNotice] = useState('')

  return (
    <>
      <PageHeader
        title="Link kích hoạt"
        subtitle="Cấp gói miễn phí qua link, ví dụ cho học viên lớp offline hoặc chương trình tặng khóa. Mới tạo nhất ở trên."
        actions={
          <Button variant="primary" icon={staffIcon.plus} onClick={() => setCreating(true)}>
            Tạo link
          </Button>
        }
      />
      {notice && (
        <p role="status" className="rounded-[8px] bg-success-bg px-3 py-2 text-[13px] font-bold text-success-fg">
          {notice}
        </p>
      )}
      <FilterBar>
        <SearchInput aria-label="Tìm link kích hoạt" value={f.text} onChange={(e) => f.setText(e.target.value)} placeholder="Tên gói hoặc ghi chú" className="w-full sm:w-[320px]" />
      </FilterBar>
      {list.isPending ? (
        <Loading text="Đang tải link kích hoạt…" />
      ) : list.isError ? (
        <RetryError error={list.error} onRetry={() => list.refetch()} title="Không thể tải link kích hoạt" />
      ) : (
        <DataTable
          caption="Link kích hoạt"
          rows={rows}
          rowKey={(l) => l.id}
          rowHref={(l) => `/quan-tri/link-kich-hoat/${l.id}`}
          twoLine
          rowMenuLabel={(l) => `Thao tác link ${l.id}`}
          rowMenu={(l) =>
            l.revokedAt
              ? [{ label: 'Xem ai đã dùng', icon: staffIcon.preview, to: `/quan-tri/link-kich-hoat/${l.id}` }]
              : [
                  { label: 'Xem ai đã dùng', icon: staffIcon.preview, to: `/quan-tri/link-kich-hoat/${l.id}` },
                  { label: 'Thu hồi', icon: staffIcon.delete, danger: true, onSelect: () => setRevoking(l) },
                ]
          }
          empty={f.params.q ? (
            <p className="font-semibold text-ink-secondary">Không có link nào khớp từ khóa.</p>
          ) : (
            <div className="flex flex-col items-start gap-2 rounded-[12px] border border-line bg-surface p-4">
              <h2 className="text-[15px] font-bold text-ink">Chưa có link kích hoạt nào</h2>
              <p className="text-[13px] text-ink-secondary">Tạo link để tặng gói cho học viên mà không cần thanh toán.</p>
            </div>
          )}
          columns={[
            {
              key: 'product',
              header: 'Gói được cấp',
              render: (l) => (
                <span className="flex min-w-0 flex-col leading-tight">
                  <span className="truncate font-bold text-ink">{l.productName}</span>
                  {l.note && (
                    <span title={l.note} className="truncate text-xs text-ink-secondary">
                      {l.note}
                    </span>
                  )}
                </span>
              ),
            },
            { key: 'used', header: 'Đã dùng', numeric: true, render: (l) => `${l.usedCount}/${l.maxUses}` },
            { key: 'expires', header: 'Hết hạn lúc', render: (l) => fmtTime(l.expiresAt) },
            { key: 'created', header: 'Tạo lúc', render: (l) => fmtTime(l.createdAt) },
            { key: 'state', header: 'Trạng thái', render: (l) => <LinkStatus link={l} /> },
          ]}
        />
      )}
      <Pager page={f.page} size={PAGE_SIZE} total={list.data?.total} busy={list.isPlaceholderData} onPage={f.setPage} />
      {creating && <LinkCreateDialog onClose={() => setCreating(false)} />}
      {revoking && (
        <RevokeLinkDialog
          link={revoking}
          onClose={() => setRevoking(null)}
          onDone={() => {
            setRevoking(null)
            setNotice(`Đã thu hồi link ${revoking.productName}.`)
          }}
        />
      )}
    </>
  )
}
