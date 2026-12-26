import { useState } from 'react'
import { Button, DataTable, PageHeader, Status, staffIcon, useListParams, Pager } from '../../../components/staff'
import { useMyPermissions } from '../api'
import { Loading, RetryError } from '../ui'
import { placementWrites, usePlacementSessions, usePlacementWrite, type PlacementSession, type SessionScope } from './api'
import { ConfirmDialog } from './ConfirmDialog'
import { SessionDialog } from './SessionDialog'
import { sessionLabel, vnClock, vnDay } from './vnTime'

const TABS: [SessionScope, string][] = [['UPCOMING', 'Sắp tới'], ['PAST', 'Đã qua']]
const resultsOf = (s: PlacementSession) => `/quan-tri/dau-vao/ket-qua?sessionId=${s.id}`

function CancelDialog({ session: s, canResult, onClose }: { session: PlacementSession; canResult: boolean; onClose: () => void }) {
  const write = usePlacementWrite()
  return (
    <ConfirmDialog
      title="Hủy ca thi Nói?"
      subtitle={sessionLabel(s)}
      confirmLabel="Hủy ca"
      busy={write.isPending}
      error={write.error}
      onClose={onClose}
      onConfirm={() => write.mutate(() => placementWrites.cancelSession(s.id), { onSuccess: onClose })}
    >
      {s.booked > 0 ? `${s.booked} người đã chọn phải chọn ca khác. Hãy gọi báo cho họ${canResult ? ' (xem trong Kết quả đầu vào, lọc theo ca)' : ''}.` : 'Chưa có ai chọn ca này.'} Không mở lại được.
    </ConfirmDialog>
  )
}

// FR-ADM-06 (D-263): ca thi Nói (cms.manage).
export function PlacementSessionsPage() {
  const f = useListParams({ q: '', scope: 'UPCOMING' })
  const scope: SessionScope = f.params.scope === 'PAST' ? 'PAST' : 'UPCOMING'
  const list = usePlacementSessions(scope, f.page)
  const perms = useMyPermissions().data
  const canResult = !!perms && (perms.has('student.view') || perms.has('placement.grade'))
  const [editing, setEditing] = useState<PlacementSession | 'new' | null>(null)
  const [cancelling, setCancelling] = useState<PlacementSession | null>(null)

  const menu = (s: PlacementSession) => [
    ...(canResult ? [{ label: 'Người thi', icon: staffIcon.preview, to: resultsOf(s) }] : []),
    ...(scope === 'UPCOMING' && s.status === 'OPEN'
      ? [
          { label: 'Sửa', icon: staffIcon.edit, onSelect: () => setEditing(s) },
          { label: 'Hủy ca', icon: staffIcon.delete, danger: true, onSelect: () => setCancelling(s) },
        ]
      : []),
  ]

  return (
    <>
      <PageHeader
        title="Ca thi Nói"
        subtitle="Giờ Việt Nam."
        actions={
          <Button variant="primary" icon={staffIcon.plus} onClick={() => setEditing('new')}>
            Tạo ca
          </Button>
        }
      />
      <div role="group" aria-label="Thời gian" className="flex gap-1">
        {TABS.map(([value, label]) => (
          <button
            key={value}
            type="button"
            aria-pressed={scope === value}
            onClick={() => f.set('scope', value)}
            className={`min-h-11 rounded-full px-4 text-[13px] font-bold md:min-h-8 ${scope === value ? 'bg-brand-soft text-brand-strong' : 'text-ink-secondary hover:bg-page'}`}
          >
            {label}
          </button>
        ))}
      </div>
      {list.isPending ? (
        <Loading text="Đang tải ca thi…" />
      ) : list.isError ? (
        <RetryError error={list.error} onRetry={() => list.refetch()} title="Không thể tải ca thi" />
      ) : (
        <DataTable
          caption="Ca thi Nói"
          rows={list.data.data}
          rowKey={(s) => s.id}
          empty={<p className="font-semibold text-ink-secondary">{scope === 'PAST' ? 'Chưa có ca đã qua.' : 'Chưa có ca sắp tới.'}</p>}
          rowMenuLabel={(s) => `Thao tác ca ${sessionLabel(s)}`}
          rowMenu={menu}
          columns={[
            { key: 'day', header: 'Ngày', render: (s) => <span className="font-bold">{vnDay(s.startsAt)}</span> },
            { key: 'start', header: 'Giờ mở', render: (s) => vnClock(s.startsAt) },
            { key: 'until', header: 'Hạn chọn ca', render: (s) => vnClock(s.entryUntil) },
            { key: 'seats', header: 'Đã chọn', numeric: true, render: (s) => `${s.booked}/${s.capacity}` },
            { key: 'state', header: 'Trạng thái', render: (s) => (s.status === 'CANCELLED' ? <Status tone="danger">Đã hủy</Status> : <Status tone={scope === 'PAST' ? 'neutral' : 'success'}>{scope === 'PAST' ? 'Đã qua' : 'Đang mở'}</Status>) },
          ]}
        />
      )}
      <Pager page={f.page} total={list.data?.total} busy={list.isPlaceholderData} onPage={f.setPage} />
      {editing && <SessionDialog session={editing === 'new' ? null : editing} onClose={() => setEditing(null)} />}
      {cancelling && <CancelDialog session={cancelling} canResult={canResult} onClose={() => setCancelling(null)} />}
    </>
  )
}
