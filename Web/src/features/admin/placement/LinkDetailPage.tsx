import { useState } from 'react'
import { useParams } from 'react-router'
import { Button, Card, DataTable, KeyValue, PageHeader, Pager } from '../../../components/staff'
import { ApiError } from '../../../lib/api'
import { useMyPermissions } from '../api'
import { Loading, RetryError } from '../ui'
import { useLinkAttempts, usePlacementLink } from './api'
import { AttemptStatus, NO_NAME } from './cells'
import { LinkState, RevokeDialog, usesText } from './LinksPage'
import { vnFull } from './vnTime'

const LIST_CRUMB = { label: 'Link đầu vào', to: '/quan-tri/dau-vao/link' }

export function PlacementLinkDetailPage() {
  const { id = '' } = useParams()
  const q = usePlacementLink(id)
  const [page, setPage] = useState(1)
  const used = useLinkAttempts(id, page, q.isSuccess)
  const perms = useMyPermissions().data
  const canResult = !!perms && (perms.has('student.view') || perms.has('placement.grade'))
  const [revoking, setRevoking] = useState(false)

  if (q.isPending) return <Loading text="Đang tải link…" />
  if (q.error instanceof ApiError && q.error.status === 404) {
    return (
      <>
        <PageHeader title="Link đầu vào" breadcrumb={[LIST_CRUMB]} />
        <p role="alert" className="font-bold text-ink-secondary">Không tìm thấy link.</p>
      </>
    )
  }
  if (q.isError) return <RetryError error={q.error} onRetry={() => q.refetch()} title="Không thể tải link" />
  const l = q.data

  return (
    <>
      <PageHeader
        breadcrumb={[LIST_CRUMB, { label: `Link #${l.id}` }]}
        title={`Link #${l.id}`}
        status={<LinkState link={l} />}
        actions={
          !l.revokedAt && (
            <Button variant="danger" onClick={() => setRevoking(true)}>
              Thu hồi
            </Button>
          )
        }
      />
      <Card title="Thông tin">
        <KeyValue
          items={[
            { label: 'Đề', value: l.testTitle },
            { label: 'Đã dùng', value: usesText(l) },
            { label: 'Hết hạn', value: vnFull(l.expiresAt) },
            { label: 'Tạo lúc', value: vnFull(l.createdAt) },
            { label: 'Thu hồi lúc', value: vnFull(l.revokedAt) },
            { label: 'Ghi chú', value: <span className="whitespace-pre-wrap break-words">{l.note || '—'}</span> },
          ]}
        />
      </Card>
      <Card title="Người đã dùng" flush>
        {used.isPending ? (
          <div className="p-4"><Loading /></div>
        ) : used.isError ? (
          <div className="p-4"><RetryError error={used.error} onRetry={() => used.refetch()} title="Không thể tải người đã dùng" /></div>
        ) : (
          <DataTable
            bare
            twoLine
            caption="Người đã dùng"
            rows={used.data.data}
            rowKey={(r) => r.id}
            rowHref={canResult ? (r) => `/quan-tri/dau-vao/ket-qua/${r.id}` : undefined}
            empty={<p className="px-4 py-3 text-[13px] font-semibold text-ink-secondary">Chưa ai dùng link này.</p>}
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
      {revoking && <RevokeDialog link={l} onClose={() => setRevoking(false)} />}
    </>
  )
}
