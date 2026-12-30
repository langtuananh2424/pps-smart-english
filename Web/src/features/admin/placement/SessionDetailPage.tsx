import { useState } from 'react'
import { useParams } from 'react-router'
import { Button, Card, DataTable, KeyValue, PageHeader, Pager } from '../../../components/staff'
import { ApiError } from '../../../lib/api'
import { useMyPermissions } from '../api'
import { Loading, RetryError } from '../ui'
import { placementWrites, usePlacementSession, usePlacementWrite, useSessionAttempts, type PlacementSession } from './api'
import { AttemptStatus, NO_NAME } from './cells'
import { ConfirmDialog } from './ConfirmDialog'
import { CopyLink } from './CopyLink'
import { RoomLink } from './RoomLink'
import { SessionDialog } from './SessionDialog'
import { listenText, orderText, SessionState, sessionTitle, usesText } from './sessionCells'
import { vnFull } from './vnTime'

const LIST_CRUMB = { label: 'Ca thi', to: '/quan-tri/dau-vao/ca-thi' }

function CloseDialog({ session: s, onClose }: { session: PlacementSession; onClose: () => void }) {
  const write = usePlacementWrite()
  return (
    <ConfirmDialog
      title="Đóng ca?"
      subtitle={`${sessionTitle(s.id, s.name)} · đã dùng ${usesText(s)}`}
      confirmLabel="Đóng ca"
      busy={write.isPending}
      error={write.error}
      onClose={onClose}
      onConfirm={() => write.mutate(() => placementWrites.closeSession(s.id), { onSuccess: onClose })}
    >
      Link không nhận người mới. Người đã bắt đầu vẫn làm hết.
    </ConfirmDialog>
  )
}

export function PlacementSessionDetailPage() {
  const { id = '' } = useParams()
  const q = usePlacementSession(id)
  const [page, setPage] = useState(1)
  const used = useSessionAttempts(id, page, q.isSuccess)
  const perms = useMyPermissions().data
  const canResult = !!perms && (perms.has('student.view') || perms.has('placement.grade'))
  const [editing, setEditing] = useState(false)
  const [closing, setClosing] = useState(false)

  if (q.isPending) return <Loading text="Đang tải ca thi…" />
  if (q.error instanceof ApiError && q.error.status === 404) {
    return (
      <>
        <PageHeader title="Ca thi" breadcrumb={[LIST_CRUMB]} />
        <p role="alert" className="font-bold text-ink-secondary">Không tìm thấy ca thi.</p>
      </>
    )
  }
  if (q.isError) return <RetryError error={q.error} onRetry={() => q.refetch()} title="Không thể tải ca thi" />
  const s = q.data

  return (
    <>
      <PageHeader
        breadcrumb={[LIST_CRUMB, { label: sessionTitle(s.id, s.name) }]}
        title={sessionTitle(s.id, s.name)}
        status={<SessionState session={s} />}
        actions={
          <>
            <Button onClick={() => setEditing(true)}>Sửa</Button>
            {!s.closedAt && (
              <Button variant="danger" onClick={() => setClosing(true)}>
                Đóng ca
              </Button>
            )}
          </>
        }
      />
      <Card title="Link">
        {s.url ? <CopyLink url={s.url} /> : <p className="font-semibold text-ink-secondary">Ca cũ, không chép lại được. Tạo ca mới.</p>}
      </Card>
      <Card title="Thông tin">
        <KeyValue
          items={[
            { label: 'Đề', value: s.testTitle },
            { label: 'Link phòng họp', value: s.roomUrl ? <RoomLink url={s.roomUrl} /> : '—' },
            { label: 'Thứ tự kỹ năng', value: orderText(s.skillOrder, s.skills) },
            { label: 'Số lần nghe', value: listenText(s.listenLimit) },
            { label: 'Số người', value: usesText(s) },
            { label: 'Hạn dùng link', value: vnFull(s.expiresAt) },
            { label: 'Tạo lúc', value: vnFull(s.createdAt) },
            ...(s.closedAt ? [{ label: 'Đóng lúc', value: vnFull(s.closedAt) }] : []),
          ]}
        />
      </Card>
      <Card title="Người làm" flush>
        {used.isPending ? (
          <div className="p-4"><Loading /></div>
        ) : used.isError ? (
          <div className="p-4"><RetryError error={used.error} onRetry={() => used.refetch()} title="Không thể tải người làm" /></div>
        ) : (
          <DataTable
            bare
            twoLine
            caption="Người làm"
            rows={used.data.data}
            rowKey={(r) => r.id}
            rowHref={canResult ? (r) => `/quan-tri/dau-vao/ket-qua/${r.id}` : undefined}
            empty={<p className="px-4 py-3 text-[13px] font-semibold text-ink-secondary">Chưa ai làm.</p>}
            columns={[
              { key: 'who', header: 'Người làm', render: (r) => r.fullName || NO_NAME },
              { key: 'phone', header: 'Số điện thoại', render: (r) => r.phoneMasked ?? '—' },
              { key: 'started', header: 'Bắt đầu', render: (r) => vnFull(r.startedAt) },
              { key: 'status', header: 'Trạng thái', render: (r) => <AttemptStatus status={r.status} /> },
            ]}
          />
        )}
      </Card>
      <Pager page={page} total={used.data?.total} onPage={setPage} />
      {editing && <SessionDialog session={s} onClose={() => setEditing(false)} />}
      {closing && <CloseDialog session={s} onClose={() => setClosing(false)} />}
    </>
  )
}
